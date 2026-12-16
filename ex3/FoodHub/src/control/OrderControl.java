package control;

import Entity.Customer;
import Entity.GroupOrder;
import Entity.ItemStatus;
import Entity.Order;
import Entity.OrderItem;
import Entity.OrderStatus;
import Entity.Payment;
import Entity.PaymentAllocation;
import Entity.PaymentStatus;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.ReaderException;
import com.google.zxing.WriterException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.imageio.ImageIO;

/**
 * Control class (singleton) for individual and group orders.
 * <p>
 * Rules:
 * <ul>
 *   <li>A group order has at most {@value GroupOrder#MAX_PARTICIPANTS} participants, including the owner.</li>
 *   <li>While the order is {@code OPENED}, each participant can add, change and remove only their own dishes,
 *       and only until they pay their part.</li>
 *   <li>Only the owner can submit the order, and only after all participants paid. After the submission,
 *       nobody can change the dishes.</li>
 *   <li>The order status follows the status of its dishes (see {@link #updateOrderStatus(Connection, int)}).</li>
 * </ul>
 * Each change runs in one database transaction.
 */
public class OrderControl {
    /** The single instance of this class. */
    private static final OrderControl instance = new OrderControl();
    /** Selects one order, with its group order data if it is a group order. */
    static final String SQL_SEL_ORDER =
            "SELECT o.OrderID, o.OwnerCustomerID, o.OrderDate, o.OrderStatus, o.SubmittedDate, g.Purpose, g.GroupCode, g.QRImagePath " +
            "FROM CustomerOrder o LEFT JOIN GroupOrder g ON o.OrderID = g.OrderID WHERE o.OrderID = ?";
    /** Selects the participants of a group order, in the order in which they joined. */
    static final String SQL_SEL_PARTICIPANTS =
            "SELECT c.CustomerID, c.FirstName, c.LastName, c.PhoneNumber, c.Email FROM Customer c " +
            "INNER JOIN GroupParticipation gp ON c.CustomerID = gp.CustomerID WHERE gp.OrderID = ? ORDER BY gp.ParticipationID";
    /** Selects the ordered dishes of an order. */
    static final String SQL_SEL_ITEMS =
            "SELECT i.OrderItemID, i.OrderID, i.AddedByCustomerID, i.DishID, d.DishName, d.StallNumber, i.Quantity, i.UnitPrice, " +
            "i.ItemStatus, i.StartedDate, i.ReadyDate FROM OrderItem i INNER JOIN Dish d ON i.DishID = d.DishID " +
            "WHERE i.OrderID = ? ORDER BY i.OrderItemID";
    /** Selects the payments of an order. */
    static final String SQL_SEL_PAYMENTS =
            "SELECT PaymentID, OrderID, CustomerID, Amount, PaymentDate, PaymentStatus FROM Payment WHERE OrderID = ? ORDER BY PaymentID";
    /** Selects the payment allocations of an order. */
    static final String SQL_SEL_ALLOCATIONS =
            "SELECT a.AllocationID, a.PaymentID, a.StallNumber, a.Amount FROM PaymentAllocation a " +
            "INNER JOIN Payment p ON a.PaymentID = p.PaymentID WHERE p.OrderID = ? ORDER BY a.AllocationID";
    /** Selects the IDs of the orders of a customer (as owner or participant), newest first. */
    static final String SQL_SEL_CUSTOMER_ORDERS =
            "SELECT DISTINCT o.OrderID FROM CustomerOrder o LEFT JOIN GroupParticipation gp ON o.OrderID = gp.OrderID " +
            "WHERE o.OwnerCustomerID = ? OR gp.CustomerID = ? ORDER BY o.OrderID DESC";
    /** Selects the IDs of the submitted orders that are not closed, oldest submission first. */
    static final String SQL_SEL_ACTIVE_ORDERS =
            "SELECT OrderID FROM CustomerOrder WHERE OrderStatus IN ('ORDERED', 'BEING_COOKED', 'READY_TO_BE_SERVED') ORDER BY SubmittedDate, OrderID";
    /** Inserts an order. */
    static final String SQL_INS_ORDER =
            "INSERT INTO CustomerOrder (OrderID, OwnerCustomerID, OrderDate, OrderStatus) VALUES (?, ?, ?, 'OPENED')";
    /** Inserts the group data of an order. */
    static final String SQL_INS_GROUP =
            "INSERT INTO GroupOrder (OrderID, Purpose, GroupCode, QRImagePath) VALUES (?, ?, ?, ?)";
    /** Inserts a participant of a group order. */
    static final String SQL_INS_PARTICIPANT =
            "INSERT INTO GroupParticipation (ParticipationID, OrderID, CustomerID) VALUES (?, ?, ?)";
    /** Inserts an ordered dish. */
    static final String SQL_INS_ITEM =
            "INSERT INTO OrderItem (OrderItemID, OrderID, AddedByCustomerID, DishID, Quantity, UnitPrice, ItemStatus) VALUES (?, ?, ?, ?, ?, ?, 'WAITING')";
    /** Characters of a group code. Similar characters (0/O, 1/I) are not used. */
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    /** Random source for group codes. */
    private final SecureRandom random = new SecureRandom();
    /** Service that calls a waiter when an order is ready. */
    private IWaiterService waiterService = new MockWaiterService();

    /** Singleton: use {@link #getInstance()}. */
    private OrderControl() {}
    /** {@return the single instance of this class} */
    public static OrderControl getInstance() { return instance; }

    /**
     * Sets the service that calls waiters.
     *
     * @param waiterService the waiter service
     */
    public void setWaiterService(IWaiterService waiterService) { this.waiterService = waiterService; }

    /**
     * Creates an individual order. The customer is the owner and the only participant.
     *
     * @param customerId ID of the customer
     * @return the new, empty order
     * @throws IllegalArgumentException if the customer is not found
     * @throws IllegalStateException    if a database error occurs
     */
    public Order createOrder(int customerId) {
        int id = Database.transaction(conn -> insertOrder(conn, customerId));
        return getOrder(id);
    }

    /**
     * Creates a group order. The customer becomes the owner and the first participant.
     * The system generates a unique group code and a QR code image of this code.
     *
     * @param ownerCustomerId ID of the owner
     * @param purpose         purpose of the order (for example "team lunch"), or empty
     * @return the new group order
     * @throws IllegalArgumentException if the customer is not found or the purpose is too long
     * @throws IllegalStateException    if a database error occurs or the QR code cannot be written
     */
    public GroupOrder createGroupOrder(int ownerCustomerId, String purpose) {
        String text = purpose == null || purpose.isBlank() ? null : Validation.text(purpose, "Purpose", 220);
        int id = Database.transaction(conn -> {
            int orderId = insertOrder(conn, ownerCustomerId);
            String code;
            do { code = newGroupCode(); } while (findOrderIdByCode(conn, code) != 0);
            try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_GROUP)) {
                stmt.setInt(1, orderId); stmt.setString(2, text); stmt.setString(3, code);
                stmt.setString(4, Consts.QR_FOLDER + "/" + code + ".png");
                stmt.executeUpdate();
            }
            insertParticipant(conn, orderId, ownerCustomerId);
            return orderId;
        });
        GroupOrder order = (GroupOrder) getOrder(id);
        getQrImage(order);
        return order;
    }

    /**
     * Adds a customer to a group order with its group code.
     * If the customer is already a participant, the method only returns the order.
     *
     * @param groupCode  the group code (case is ignored)
     * @param customerId ID of the customer who joins
     * @return the group order
     * @throws IllegalArgumentException if the code is not found, the order is not open, or the group is full
     * @throws IllegalStateException    if a database error occurs
     */
    public GroupOrder joinGroupOrder(String groupCode, int customerId) {
        String code = Validation.text(groupCode, "Group code", 35).toUpperCase();
        int id = Database.transaction(conn -> {
            int orderId = findOrderIdByCode(conn, code);
            if (orderId == 0) throw new IllegalArgumentException("No group order has the code " + code + ".");
            GroupOrder order = (GroupOrder) readOrder(conn, orderId);
            if (order.isParticipant(customerId)) return orderId;
            if (order.getStatus() != OrderStatus.OPENED) throw new IllegalArgumentException("This group order is already submitted. You cannot join it.");
            if (!order.canJoin()) throw new IllegalArgumentException("This group order is full (" + GroupOrder.MAX_PARTICIPANTS + " participants).");
            requireCustomer(conn, customerId);
            insertParticipant(conn, orderId, customerId);
            return orderId;
        });
        return (GroupOrder) getOrder(id);
    }

    /**
     * Gets an order with its participants, dishes and payments.
     *
     * @param orderId ID of the order
     * @return the order ({@link GroupOrder} for a group order)
     * @throws IllegalArgumentException if the order is not found
     * @throws IllegalStateException    if the database cannot be read
     */
    public Order getOrder(int orderId) {
        try (Connection conn = Database.open()) {
            return readOrder(conn, orderId);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Gets the orders of a customer: the orders that the customer owns or participates in.
     *
     * @param customerId ID of the customer
     * @return the orders, newest first
     * @throws IllegalStateException if the database cannot be read
     */
    public ArrayList<Order> getOrdersOfCustomer(int customerId) {
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(SQL_SEL_CUSTOMER_ORDERS)) {
            stmt.setInt(1, customerId); stmt.setInt(2, customerId);
            return readOrders(conn, stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Gets the submitted orders that are not served and not canceled, for the staff.
     *
     * @param employeeId ID of the staff member
     * @return the active orders, oldest submission first
     * @throws IllegalArgumentException if the employee is not a staff member
     * @throws IllegalStateException    if the database cannot be read
     */
    public ArrayList<Order> getActiveOrders(int employeeId) {
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(SQL_SEL_ACTIVE_ORDERS)) {
            KitchenControl.staffRole(conn, employeeId);
            return readOrders(conn, stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Adds a dish to an open order. The unit price is the current dish price.
     * If the customer already ordered this dish in the order, the method increases the quantity of that item.
     *
     * @param orderId    ID of the order
     * @param customerId ID of the participant who orders the dish
     * @param dishId     ID of the dish
     * @param quantity   quantity, 1 to {@value Consts#MAX_QUANTITY}
     * @throws IllegalArgumentException if the order cannot be changed by this customer, the dish is not found,
     *                                  or the quantity is not valid
     * @throws IllegalStateException    if a database error occurs
     */
    public void addItem(int orderId, int customerId, int dishId, int quantity) {
        validateQuantity(quantity);
        Database.transaction(conn -> {
            Order order = readOrder(conn, orderId);
            requireEditable(order, customerId);
            for (OrderItem item : order.getItemsOf(customerId)) {
                if (item.getDishId() == dishId) {
                    validateQuantity(item.getQuantity() + quantity);
                    setQuantity(conn, item.getOrderItemId(), item.getQuantity() + quantity);
                    return true;
                }
            }
            BigDecimal price;
            try (PreparedStatement stmt = conn.prepareStatement("SELECT Price FROM Dish WHERE DishID = ?")) {
                stmt.setInt(1, dishId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("The dish is not found. Reload the menu.");
                    price = rs.getBigDecimal(1);
                }
            }
            try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_ITEM)) {
                stmt.setInt(1, Database.nextId(conn, "OrderItem", "OrderItemID")); stmt.setInt(2, orderId);
                stmt.setInt(3, customerId); stmt.setInt(4, dishId); stmt.setInt(5, quantity); stmt.setBigDecimal(6, price);
                stmt.executeUpdate();
            }
            return true;
        });
    }

    /**
     * Changes the quantity of an ordered dish. Only the participant who added the dish can change it.
     *
     * @param orderItemId ID of the order item
     * @param customerId  ID of the participant
     * @param quantity    the new quantity, 1 to {@value Consts#MAX_QUANTITY}
     * @throws IllegalArgumentException if the item cannot be changed by this customer, or the quantity is not valid
     * @throws IllegalStateException    if a database error occurs
     */
    public void updateItemQuantity(int orderItemId, int customerId, int quantity) {
        validateQuantity(quantity);
        Database.transaction(conn -> {
            requireOwnItem(conn, orderItemId, customerId);
            setQuantity(conn, orderItemId, quantity);
            return true;
        });
    }

    /**
     * Removes an ordered dish. Only the participant who added the dish can remove it.
     *
     * @param orderItemId ID of the order item
     * @param customerId  ID of the participant
     * @throws IllegalArgumentException if the item cannot be changed by this customer
     * @throws IllegalStateException    if a database error occurs
     */
    public void removeItem(int orderItemId, int customerId) {
        Database.transaction(conn -> {
            requireOwnItem(conn, orderItemId, customerId);
            try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM OrderItem WHERE OrderItemID = ?")) {
                stmt.setInt(1, orderItemId); stmt.executeUpdate();
            }
            return true;
        });
    }

    /**
     * Submits an order. Only the owner can submit it, and only after all participants paid their parts.
     * The status becomes {@code ORDERED}, and the dishes go to the kitchens of their stalls.
     * The preparation limit of {@value Consts#PREPARATION_LIMIT_MINUTES} minutes starts now.
     *
     * @param orderId    ID of the order
     * @param customerId ID of the customer who submits (must be the owner)
     * @return the submitted order
     * @throws IllegalArgumentException if the customer is not the owner, the order is not open or empty,
     *                                  or a participant did not pay
     * @throws IllegalStateException    if a database error occurs
     */
    public Order submitOrder(int orderId, int customerId) {
        Database.transaction(conn -> {
            Order order = readOrder(conn, orderId);
            if (order.getOwnerCustomerId() != customerId) throw new IllegalArgumentException("Only the order owner can submit the order.");
            if (order.getStatus() != OrderStatus.OPENED) throw new IllegalArgumentException("The order is already submitted.");
            if (order.getItems().isEmpty()) throw new IllegalArgumentException("Add at least one dish before you submit the order.");
            List<String> unpaid = order.getParticipants().stream().filter(c -> !order.hasPaid(c.getCustomerId()))
                    .map(Customer::getFullName).toList();
            if (!unpaid.isEmpty()) throw new IllegalArgumentException("These participants did not pay yet: " + String.join(", ", unpaid) + ".");
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE CustomerOrder SET OrderStatus = 'ORDERED', SubmittedDate = ? WHERE OrderID = ? AND OrderStatus = 'OPENED'")) {
                stmt.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now())); stmt.setInt(2, orderId);
                stmt.executeUpdate();
            }
            return true;
        });
        return getOrder(orderId);
    }

    /**
     * Records that the waiter arrived and served a ready order. The ready dishes become {@code SERVED},
     * and the order is closed ({@code SERVED}).
     *
     * @param orderId    ID of the order
     * @param employeeId ID of the staff member who records the serving
     * @throws IllegalArgumentException if the employee is not a staff member or the order is not ready to be served
     * @throws IllegalStateException    if a database error occurs
     */
    public void serveOrder(int orderId, int employeeId) {
        Database.transaction(conn -> {
            KitchenControl.staffRole(conn, employeeId);
            try (PreparedStatement stmt = conn.prepareStatement(
                    "UPDATE CustomerOrder SET OrderStatus = 'SERVED' WHERE OrderID = ? AND OrderStatus = 'READY_TO_BE_SERVED'")) {
                stmt.setInt(1, orderId);
                if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("The order is not ready to be served. Reload the list.");
            }
            try (PreparedStatement stmt = conn.prepareStatement("UPDATE OrderItem SET ItemStatus = 'SERVED' WHERE OrderID = ? AND ItemStatus = 'READY'")) {
                stmt.setInt(1, orderId); stmt.executeUpdate();
            }
            return true;
        });
    }

    /**
     * Gets the QR code image of a group order. If the image file is missing, the method writes it.
     *
     * @param order the group order
     * @return the path of the PNG image
     * @throws IllegalStateException if the image cannot be written
     */
    public Path getQrImage(GroupOrder order) {
        Path file = Consts.dataFolder(order.getQrImagePath());
        if (Files.isRegularFile(file)) return file;
        try {
            BitMatrix matrix = new QRCodeWriter().encode(order.getGroupCode(), BarcodeFormat.QR_CODE, 220, 220);
            BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matrix.getWidth(); x++) {
                for (int y = 0; y < matrix.getHeight(); y++) image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
            }
            Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
            return file;
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Cannot write the QR code image. " + e.getMessage(), e);
        }
    }

    /**
     * Reads the group code from a QR code image, so that a customer can join a group order with the QR code.
     *
     * @param image the image file (PNG, JPG, GIF or BMP)
     * @return the group code in the QR code
     * @throws IllegalArgumentException if the file is not an image or has no readable QR code
     */
    public String readGroupCode(Path image) {
        try {
            BufferedImage picture = ImageIO.read(image.toFile());
            if (picture == null) throw new IllegalArgumentException("The file is not an image.");
            int[] pixels = picture.getRGB(0, 0, picture.getWidth(), picture.getHeight(), null, 0, picture.getWidth());
            RGBLuminanceSource source = new RGBLuminanceSource(picture.getWidth(), picture.getHeight(), pixels);
            return new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source))).getText().trim();
        } catch (NotFoundException e) {
            throw new IllegalArgumentException("The image has no QR code.", e);
        } catch (ReaderException | IOException e) {
            throw new IllegalArgumentException("Cannot read the QR code. " + e.getMessage(), e);
        }
    }

    /**
     * Updates the order status from the status of its dishes. The method changes only submitted orders that are not closed:
     * <ul>
     *   <li>all dishes canceled → {@code CANCELED};</li>
     *   <li>all dishes that are not canceled are ready → {@code READY_TO_BE_SERVED} (the caller must call a waiter);</li>
     *   <li>a dish is being cooked or ready → {@code BEING_COOKED};</li>
     *   <li>else → {@code ORDERED}.</li>
     * </ul>
     *
     * @param conn    connection of the current transaction
     * @param orderId ID of the order
     * @return {@code true} if the order just became ready to be served, so a waiter must be called
     * @throws SQLException if a database error occurs
     */
    static boolean updateOrderStatus(Connection conn, int orderId) throws SQLException {
        Order order = readOrder(conn, orderId);
        OrderStatus old = order.getStatus();
        if (old != OrderStatus.ORDERED && old != OrderStatus.BEING_COOKED && old != OrderStatus.READY_TO_BE_SERVED) return false;
        List<ItemStatus> live = order.getItems().stream().map(OrderItem::getStatus).filter(s -> s != ItemStatus.CANCELED).toList();
        OrderStatus status;
        if (live.isEmpty()) status = OrderStatus.CANCELED;
        else if (live.stream().allMatch(s -> s == ItemStatus.READY || s == ItemStatus.SERVED)) status = OrderStatus.READY_TO_BE_SERVED;
        else if (live.stream().anyMatch(s -> s != ItemStatus.WAITING)) status = OrderStatus.BEING_COOKED;
        else status = OrderStatus.ORDERED;
        if (status == old) return false;
        try (PreparedStatement stmt = conn.prepareStatement("UPDATE CustomerOrder SET OrderStatus = ? WHERE OrderID = ?")) {
            stmt.setString(1, status.name()); stmt.setInt(2, orderId); stmt.executeUpdate();
        }
        return status == OrderStatus.READY_TO_BE_SERVED;
    }

    /**
     * Calls a waiter for an order that became ready. Call this after the transaction commits.
     *
     * @param orderId ID of the ready order
     */
    void callWaiter(int orderId) { waiterService.callWaiter(getOrder(orderId)); }

    /**
     * Reads an order with its participants, dishes, payments and allocations.
     *
     * @param conn    open connection
     * @param orderId ID of the order
     * @return the order
     * @throws IllegalArgumentException if the order is not found
     * @throws SQLException             if a query fails
     */
    static Order readOrder(Connection conn, int orderId) throws SQLException {
        Order order;
        try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_ORDER)) {
            stmt.setInt(1, orderId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Order " + orderId + " is not found. Reload the list.");
                OrderStatus status = OrderStatus.valueOf(rs.getString("OrderStatus"));
                LocalDateTime date = Database.time(rs.getTimestamp("OrderDate"));
                String code = rs.getString("GroupCode");
                order = code == null ? new Order(orderId, rs.getInt("OwnerCustomerID"), date, status)
                        : new GroupOrder(orderId, rs.getInt("OwnerCustomerID"), date, status, rs.getString("Purpose"), code, rs.getString("QRImagePath"));
                order.setSubmittedDate(Database.time(rs.getTimestamp("SubmittedDate")));
            }
        }
        if (order.isGroupOrder()) {
            try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_PARTICIPANTS)) {
                stmt.setInt(1, orderId);
                try (ResultSet rs = stmt.executeQuery()) {
                    while (rs.next()) order.getParticipants().add(new Customer(rs.getInt("CustomerID"), rs.getString("FirstName"),
                            rs.getString("LastName"), rs.getString("PhoneNumber"), rs.getString("Email")));
                }
            }
        } else {
            order.getParticipants().add(CustomerControl.readById(conn, order.getOwnerCustomerId()));
        }
        try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_ITEMS)) {
            stmt.setInt(1, orderId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) order.getItems().add(readItem(rs));
            }
        }
        try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_PAYMENTS)) {
            stmt.setInt(1, orderId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) order.getPayments().add(new Payment(rs.getInt("PaymentID"), orderId, rs.getInt("CustomerID"),
                        rs.getDouble("Amount"), Database.time(rs.getTimestamp("PaymentDate")), PaymentStatus.valueOf(rs.getString("PaymentStatus"))));
            }
        }
        try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_ALLOCATIONS)) {
            stmt.setInt(1, orderId);
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    PaymentAllocation allocation = new PaymentAllocation(rs.getInt("AllocationID"), rs.getInt("PaymentID"),
                            rs.getInt("StallNumber"), rs.getDouble("Amount"));
                    for (Payment payment : order.getPayments()) {
                        if (payment.getPaymentId() == allocation.getPaymentId()) payment.getAllocations().add(allocation);
                    }
                }
            }
        }
        return order;
    }

    /**
     * Converts the current row of an item query ({@link #SQL_SEL_ITEMS} columns) to an order item.
     *
     * @param rs result set on an item row
     * @return the order item
     * @throws SQLException if a column cannot be read
     */
    static OrderItem readItem(ResultSet rs) throws SQLException {
        OrderItem item = new OrderItem(rs.getInt("OrderItemID"), rs.getInt("OrderID"), rs.getInt("AddedByCustomerID"),
                rs.getInt("DishID"), rs.getString("DishName"), rs.getInt("StallNumber"), rs.getInt("Quantity"),
                rs.getDouble("UnitPrice"), ItemStatus.valueOf(rs.getString("ItemStatus")));
        item.setStartedDate(Database.time(rs.getTimestamp("StartedDate")));
        item.setReadyDate(Database.time(rs.getTimestamp("ReadyDate")));
        return item;
    }

    /**
     * Runs a query that returns order IDs and reads each order.
     *
     * @param conn open connection
     * @param stmt prepared query with an OrderID column
     * @return the orders, in query order
     * @throws SQLException if a query fails
     */
    private ArrayList<Order> readOrders(Connection conn, PreparedStatement stmt) throws SQLException {
        ArrayList<Integer> ids = new ArrayList<>();
        try (ResultSet rs = stmt.executeQuery()) { while (rs.next()) ids.add(rs.getInt("OrderID")); }
        ArrayList<Order> orders = new ArrayList<>();
        for (int id : ids) orders.add(readOrder(conn, id));
        return orders;
    }

    /**
     * Inserts a new open order.
     *
     * @param conn       connection of the current transaction
     * @param customerId ID of the owner
     * @return the new order ID
     * @throws IllegalArgumentException if the customer is not found
     * @throws SQLException             if a database error occurs
     */
    private int insertOrder(Connection conn, int customerId) throws SQLException {
        requireCustomer(conn, customerId);
        int orderId = Database.nextId(conn, "CustomerOrder", "OrderID");
        try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_ORDER)) {
            stmt.setInt(1, orderId); stmt.setInt(2, customerId); stmt.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now()));
            stmt.executeUpdate();
        }
        return orderId;
    }

    /**
     * Inserts a participant of a group order.
     *
     * @param conn       connection of the current transaction
     * @param orderId    ID of the group order
     * @param customerId ID of the participant
     * @throws SQLException if a database error occurs
     */
    private void insertParticipant(Connection conn, int orderId, int customerId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_PARTICIPANT)) {
            stmt.setInt(1, Database.nextId(conn, "GroupParticipation", "ParticipationID"));
            stmt.setInt(2, orderId); stmt.setInt(3, customerId);
            stmt.executeUpdate();
        }
    }

    /**
     * Finds a group order by its code.
     *
     * @param conn open connection
     * @param code the group code
     * @return the order ID, or 0 if no group order has this code
     * @throws SQLException if the query fails
     */
    private int findOrderIdByCode(Connection conn, String code) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT OrderID FROM GroupOrder WHERE UCASE(GroupCode) = ?")) {
            stmt.setString(1, code);
            try (ResultSet rs = stmt.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }

    /** {@return a random group code, for example "FH-7KQ2M9XA"} */
    private String newGroupCode() {
        StringBuilder code = new StringBuilder("FH-");
        for (int i = 0; i < 8; i++) code.append(CODE_CHARS.charAt(random.nextInt(CODE_CHARS.length())));
        return code.toString();
    }

    /**
     * Checks that a customer exists.
     *
     * @param conn       open connection
     * @param customerId ID of the customer
     * @throws IllegalArgumentException if the customer is not found
     * @throws SQLException             if the query fails
     */
    private void requireCustomer(Connection conn, int customerId) throws SQLException {
        if (CustomerControl.readById(conn, customerId) == null) throw new IllegalArgumentException("Customer not found. Sign in again.");
    }

    /**
     * Checks that a customer can change their dishes in an order: the order is open, the customer is a participant,
     * and PayMe did not confirm a payment of the customer for this order yet.
     *
     * @param order      the order
     * @param customerId ID of the customer
     * @throws IllegalArgumentException if the customer cannot change their dishes
     */
    private void requireEditable(Order order, int customerId) {
        if (order.getStatus() != OrderStatus.OPENED) throw new IllegalArgumentException("The order is submitted. You cannot change its dishes.");
        if (!order.isParticipant(customerId)) throw new IllegalArgumentException("You are not a participant of this order.");
        if (order.getPayments().stream().anyMatch(p -> p.getCustomerId() == customerId && p.getStatus() == PaymentStatus.CONFIRMED)) {
            throw new IllegalArgumentException("You already paid your part. You cannot change your dishes.");
        }
    }

    /**
     * Checks that an order item belongs to a customer and that the customer can change it.
     *
     * @param conn        connection of the current transaction
     * @param orderItemId ID of the order item
     * @param customerId  ID of the customer
     * @throws IllegalArgumentException if the item is not found, belongs to another participant, or cannot be changed
     * @throws SQLException             if a query fails
     */
    private void requireOwnItem(Connection conn, int orderItemId, int customerId) throws SQLException {
        int orderId, addedBy;
        try (PreparedStatement stmt = conn.prepareStatement("SELECT OrderID, AddedByCustomerID FROM OrderItem WHERE OrderItemID = ?")) {
            stmt.setInt(1, orderItemId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("The dish is not in the order. Reload the order.");
                orderId = rs.getInt(1); addedBy = rs.getInt(2);
            }
        }
        if (addedBy != customerId) throw new IllegalArgumentException("You can change only the dishes that you ordered.");
        requireEditable(readOrder(conn, orderId), customerId);
    }

    /**
     * Sets the quantity of an order item.
     *
     * @param conn        connection of the current transaction
     * @param orderItemId ID of the order item
     * @param quantity    the new quantity
     * @throws SQLException if a database error occurs
     */
    private void setQuantity(Connection conn, int orderItemId, int quantity) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("UPDATE OrderItem SET Quantity = ? WHERE OrderItemID = ?")) {
            stmt.setInt(1, quantity); stmt.setInt(2, orderItemId); stmt.executeUpdate();
        }
    }

    /**
     * Checks an ordered quantity.
     *
     * @param quantity the quantity
     * @throws IllegalArgumentException if the quantity is not 1 to {@value Consts#MAX_QUANTITY}
     */
    private void validateQuantity(int quantity) {
        if (quantity < 1 || quantity > Consts.MAX_QUANTITY) throw new IllegalArgumentException("Quantity must be 1 to " + Consts.MAX_QUANTITY + ".");
    }

    /**
     * Wraps a read error in an exception with a message for the user.
     *
     * @param e the database error
     * @return the exception to throw
     */
    private IllegalStateException readFailure(SQLException e) {
        return new IllegalStateException("Cannot load the order information. " + e.getMessage(), e);
    }
}
