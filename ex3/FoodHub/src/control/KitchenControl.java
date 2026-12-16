package control;

import Entity.ItemStatus;
import Entity.Order;
import Entity.OrderItem;
import Entity.Refund;
import Entity.Stall;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Control class (singleton) for the stall kitchens: the preparation of the ordered dishes.
 * <p>
 * Rules:
 * <ul>
 *   <li>Staff members (the stall representatives of a stall, and the market managers) report when they start
 *       and finish each dish.</li>
 *   <li>A stall can pause its kitchen. Its unready dishes keep their status and continue from it when the stall resumes.</li>
 *   <li>A dish that is not ready {@value Consts#PREPARATION_LIMIT_MINUTES} minutes after the submission is canceled
 *       and fully refunded. The limit keeps running during a pause.</li>
 *   <li>If a stall stays paused for more than {@value Consts#PAUSE_LIMIT_MINUTES} minutes, all its unready dishes
 *       are canceled and fully refunded.</li>
 * </ul>
 */
public class KitchenControl {
    /** The single instance of this class. */
    private static final KitchenControl instance = new KitchenControl();
    /** Columns of a stall query. */
    private static final String STALL_COLUMNS = "s.StallNumber, s.StallName, s.FloorNumber, s.XCoord, s.YCoord, s.PausedSince";
    /** Selects the unready dishes of submitted orders that passed a time limit. Parameters: latest submission time, latest pause start. */
    static final String SQL_SEL_LATE_ITEMS =
            "SELECT i.OrderItemID, i.OrderID, i.AddedByCustomerID, i.DishID, d.DishName, d.StallNumber, i.Quantity, i.UnitPrice, " +
            "i.ItemStatus, i.StartedDate, i.ReadyDate FROM ((OrderItem i INNER JOIN Dish d ON i.DishID = d.DishID) " +
            "INNER JOIN CustomerOrder o ON i.OrderID = o.OrderID) INNER JOIN Stall s ON d.StallNumber = s.StallNumber " +
            "WHERE i.ItemStatus IN ('WAITING', 'BEING_COOKED') AND o.OrderStatus IN ('ORDERED', 'BEING_COOKED') " +
            "AND (o.SubmittedDate <= ? OR s.PausedSince < ?) ORDER BY i.OrderItemID";
    /** Selects the IDs of the active orders that have dishes of a stall. Parameter: stall number. */
    static final String SQL_SEL_STALL_ORDERS =
            "SELECT DISTINCT o.OrderID, o.SubmittedDate FROM (CustomerOrder o INNER JOIN OrderItem i ON o.OrderID = i.OrderID) " +
            "INNER JOIN Dish d ON i.DishID = d.DishID WHERE d.StallNumber = ? " +
            "AND o.OrderStatus IN ('ORDERED', 'BEING_COOKED', 'READY_TO_BE_SERVED') ORDER BY o.SubmittedDate, o.OrderID";
    /** Selects the numbers of the stalls that have dishes (not canceled) in active orders. */
    static final String SQL_SEL_BUSY_STALLS =
            "SELECT DISTINCT d.StallNumber FROM (CustomerOrder o INNER JOIN OrderItem i ON o.OrderID = i.OrderID) " +
            "INNER JOIN Dish d ON i.DishID = d.DishID WHERE i.ItemStatus <> 'CANCELED' " +
            "AND o.OrderStatus IN ('ORDERED', 'BEING_COOKED', 'READY_TO_BE_SERVED') ORDER BY d.StallNumber";

    /** Singleton: use {@link #getInstance()}. */
    private KitchenControl() {}
    /** {@return the single instance of this class} */
    public static KitchenControl getInstance() { return instance; }

    /**
     * Gets the stalls that a staff member works for: all stalls for a market manager,
     * and the assigned stalls for a stall representative.
     *
     * @param employeeId ID of the staff member
     * @return the stalls with their pause state, ordered by stall number
     * @throws IllegalArgumentException if the employee is not a staff member
     * @throws IllegalStateException    if the database cannot be read
     */
    public ArrayList<Stall> getStallsForStaff(int employeeId) {
        return Database.transaction(conn -> {
            boolean manager = staffRole(conn, employeeId).equals("MARKET_MANAGER");
            String sql = manager ? "SELECT " + STALL_COLUMNS + " FROM Stall s ORDER BY s.StallNumber"
                    : "SELECT " + STALL_COLUMNS + " FROM Stall s INNER JOIN StallRepresentative r ON s.StallNumber = r.StallNumber " +
                      "WHERE r.EmployeeID = ? ORDER BY s.StallNumber";
            try (PreparedStatement stmt = conn.prepareStatement(sql)) {
                if (!manager) stmt.setInt(1, employeeId);
                ArrayList<Stall> stalls = new ArrayList<>();
                try (ResultSet rs = stmt.executeQuery()) { while (rs.next()) stalls.add(readStall(rs)); }
                return stalls;
            }
        });
    }

    /**
     * Gets the stalls that have dishes in their kitchen queue: dishes that are not canceled, in active orders.
     *
     * @return the stall numbers, in ascending order
     * @throws IllegalStateException if the database cannot be read
     */
    public ArrayList<Integer> getStallsWithDishes() {
        return Database.transaction(conn -> {
            ArrayList<Integer> numbers = new ArrayList<>();
            try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_BUSY_STALLS); ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) numbers.add(rs.getInt(1));
            }
            return numbers;
        });
    }

    /**
     * Gets the stall with its current pause state.
     *
     * @param stallNumber number of the stall
     * @return the stall
     * @throws IllegalArgumentException if the stall is not found
     * @throws IllegalStateException    if the database cannot be read
     */
    public Stall getStall(int stallNumber) {
        return Database.transaction(conn -> readStall(conn, stallNumber));
    }

    /**
     * Gets the kitchen queue of a stall: the active orders that contain dishes of the stall.
     * Each returned order contains only the dishes of this stall that are not canceled.
     *
     * @param stallNumber number of the stall
     * @param employeeId  ID of the staff member
     * @return the orders, oldest submission first
     * @throws IllegalArgumentException if the employee cannot work for the stall
     * @throws IllegalStateException    if the database cannot be read
     */
    public ArrayList<Order> getKitchenQueue(int stallNumber, int employeeId) {
        return Database.transaction(conn -> {
            requireStallStaff(conn, stallNumber, employeeId);
            ArrayList<Integer> ids = new ArrayList<>();
            try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_STALL_ORDERS)) {
                stmt.setInt(1, stallNumber);
                try (ResultSet rs = stmt.executeQuery()) { while (rs.next()) ids.add(rs.getInt("OrderID")); }
            }
            ArrayList<Order> orders = new ArrayList<>();
            for (int id : ids) {
                Order order = OrderControl.readOrder(conn, id);
                order.getItems().removeIf(i -> i.getStallNumber() != stallNumber || i.getStatus() == ItemStatus.CANCELED);
                orders.add(order);
            }
            return orders;
        });
    }

    /**
     * Records that the stall started to prepare a dish ({@code WAITING} → {@code BEING_COOKED}).
     *
     * @param orderItemId ID of the ordered dish
     * @param employeeId  ID of the staff member
     * @throws IllegalArgumentException if the employee cannot work for the stall, the stall is paused,
     *                                  or the dish is not waiting
     * @throws IllegalStateException    if a database error occurs
     */
    public void startItem(int orderItemId, int employeeId) {
        changeItem(orderItemId, employeeId, ItemStatus.WAITING, ItemStatus.BEING_COOKED, "StartedDate");
    }

    /**
     * Records that a dish is ready ({@code BEING_COOKED} → {@code READY}). When all dishes of the order
     * that are not canceled are ready, the system calls a waiter.
     *
     * @param orderItemId ID of the ordered dish
     * @param employeeId  ID of the staff member
     * @throws IllegalArgumentException if the employee cannot work for the stall, the stall is paused,
     *                                  or the dish is not being cooked
     * @throws IllegalStateException    if a database error occurs
     */
    public void finishItem(int orderItemId, int employeeId) {
        changeItem(orderItemId, employeeId, ItemStatus.BEING_COOKED, ItemStatus.READY, "ReadyDate");
    }

    /**
     * Pauses the kitchen of a stall. The unready dishes of the stall stop where they are.
     *
     * @param stallNumber number of the stall
     * @param employeeId  ID of the staff member
     * @throws IllegalArgumentException if the employee cannot work for the stall or the stall is already paused
     * @throws IllegalStateException    if a database error occurs
     */
    public void pauseStall(int stallNumber, int employeeId) {
        setPause(stallNumber, employeeId, Timestamp.valueOf(LocalDateTime.now()), "PausedSince IS NULL", "The stall is already paused.");
    }

    /**
     * Resumes the kitchen of a paused stall. Each unready dish continues from its status before the pause.
     *
     * @param stallNumber number of the stall
     * @param employeeId  ID of the staff member
     * @throws IllegalArgumentException if the employee cannot work for the stall or the stall is not paused
     * @throws IllegalStateException    if a database error occurs
     */
    public void resumeStall(int stallNumber, int employeeId) {
        enforceTimeLimits(LocalDateTime.now());
        setPause(stallNumber, employeeId, null, "PausedSince IS NOT NULL", "The stall is not paused.");
    }

    /**
     * Applies the time limits at a given time. It cancels and fully refunds each unready dish of a submitted order when:
     * <ul>
     *   <li>the order was submitted {@value Consts#PREPARATION_LIMIT_MINUTES} minutes or more before {@code now}, or</li>
     *   <li>the stall of the dish has been paused for more than {@value Consts#PAUSE_LIMIT_MINUTES} minutes.</li>
     * </ul>
     * Then it updates the status of each changed order, and calls a waiter for each order that became ready.
     *
     * @param now the current time
     * @return the number of canceled dishes
     * @throws IllegalStateException if a database error occurs
     */
    public int enforceTimeLimits(LocalDateTime now) {
        ArrayList<Refund> refunds = new ArrayList<>();
        Set<Integer> ready = new LinkedHashSet<>();
        int canceled = Database.transaction(conn -> {
            ArrayList<OrderItem> late = new ArrayList<>();
            try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_LATE_ITEMS)) {
                stmt.setTimestamp(1, Timestamp.valueOf(now.minusMinutes(Consts.PREPARATION_LIMIT_MINUTES)));
                stmt.setTimestamp(2, Timestamp.valueOf(now.minusMinutes(Consts.PAUSE_LIMIT_MINUTES)));
                try (ResultSet rs = stmt.executeQuery()) { while (rs.next()) late.add(OrderControl.readItem(rs)); }
            }
            Set<Integer> orders = new LinkedHashSet<>();
            for (OrderItem item : late) {
                try (PreparedStatement stmt = conn.prepareStatement("UPDATE OrderItem SET ItemStatus = 'CANCELED' WHERE OrderItemID = ?")) {
                    stmt.setInt(1, item.getOrderItemId()); stmt.executeUpdate();
                }
                Refund refund = PaymentControl.recordRefund(conn, item, now);
                if (refund != null) refunds.add(refund);
                orders.add(item.getOrderId());
            }
            for (int orderId : orders) if (OrderControl.updateOrderStatus(conn, orderId)) ready.add(orderId);
            return late.size();
        });
        PaymentControl.getInstance().sendRefunds(refunds);
        for (int orderId : ready) OrderControl.getInstance().callWaiter(orderId);
        return canceled;
    }

    /**
     * Changes the status of a dish of a submitted order and updates the order status.
     * First, the method applies the time limits, so a late dish is canceled and cannot change.
     *
     * @param orderItemId ID of the ordered dish
     * @param employeeId  ID of the staff member
     * @param from        the status that the dish must have
     * @param to          the new status
     * @param timeColumn  the time column to set to the current time
     * @throws IllegalArgumentException if the change is not allowed
     * @throws IllegalStateException    if a database error occurs
     */
    private void changeItem(int orderItemId, int employeeId, ItemStatus from, ItemStatus to, String timeColumn) {
        LocalDateTime now = LocalDateTime.now();
        enforceTimeLimits(now);
        int[] result = Database.transaction(conn -> {
            int orderId, stallNumber;
            ItemStatus status;
            try (PreparedStatement stmt = conn.prepareStatement(
                    "SELECT i.OrderID, i.ItemStatus, d.StallNumber FROM OrderItem i INNER JOIN Dish d ON i.DishID = d.DishID WHERE i.OrderItemID = ?")) {
                stmt.setInt(1, orderItemId);
                try (ResultSet rs = stmt.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("The dish is not found. Reload the queue.");
                    orderId = rs.getInt(1); status = ItemStatus.valueOf(rs.getString(2)); stallNumber = rs.getInt(3);
                }
            }
            requireStallStaff(conn, stallNumber, employeeId);
            if (readStall(conn, stallNumber).isPaused()) throw new IllegalArgumentException("The stall kitchen is paused. Resume it first.");
            if (status == ItemStatus.CANCELED) throw new IllegalArgumentException("The dish was canceled and refunded, because the time limit passed.");
            if (status != from) throw new IllegalArgumentException("The dish status is " + status + ". Reload the queue.");
            Order order = OrderControl.readOrder(conn, orderId);
            if (order.getSubmittedDate() == null) throw new IllegalArgumentException("The order is not submitted yet.");
            try (PreparedStatement stmt = conn.prepareStatement("UPDATE OrderItem SET ItemStatus = ?, " + timeColumn + " = ? WHERE OrderItemID = ?")) {
                stmt.setString(1, to.name()); stmt.setTimestamp(2, Timestamp.valueOf(now)); stmt.setInt(3, orderItemId);
                stmt.executeUpdate();
            }
            return new int[] {orderId, OrderControl.updateOrderStatus(conn, orderId) ? 1 : 0};
        });
        if (result[1] == 1) OrderControl.getInstance().callWaiter(result[0]);
    }

    /**
     * Sets or clears the pause of a stall.
     *
     * @param stallNumber number of the stall
     * @param employeeId  ID of the staff member
     * @param value       the pause start time, or {@code null} to resume
     * @param condition   SQL condition that the stall must meet
     * @param error       message if the condition is not met
     * @throws IllegalArgumentException if the employee cannot work for the stall or the condition is not met
     * @throws IllegalStateException    if a database error occurs
     */
    private void setPause(int stallNumber, int employeeId, Timestamp value, String condition, String error) {
        Database.transaction(conn -> {
            requireStallStaff(conn, stallNumber, employeeId);
            try (PreparedStatement stmt = conn.prepareStatement("UPDATE Stall SET PausedSince = ? WHERE StallNumber = ? AND " + condition)) {
                stmt.setTimestamp(1, value); stmt.setInt(2, stallNumber);
                if (stmt.executeUpdate() != 1) throw new IllegalArgumentException(error);
            }
            return true;
        });
    }

    /**
     * Gets the role of a staff member.
     *
     * @param conn       open connection
     * @param employeeId ID of the employee
     * @return {@code MARKET_MANAGER} or {@code STALL_REPRESENTATIVE}
     * @throws IllegalArgumentException if the employee is not a staff member
     * @throws SQLException             if the query fails
     */
    static String staffRole(Connection conn, int employeeId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT StaffRole FROM Staff WHERE EmployeeID = ?")) {
            stmt.setInt(1, employeeId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Employee " + employeeId + " is not a staff member.");
                return rs.getString(1);
            }
        }
    }

    /**
     * Checks that a staff member can work for a stall: a market manager, or a representative of the stall.
     *
     * @param conn        open connection
     * @param stallNumber number of the stall
     * @param employeeId  ID of the employee
     * @throws IllegalArgumentException if the employee cannot work for the stall
     * @throws SQLException             if a query fails
     */
    private static void requireStallStaff(Connection conn, int stallNumber, int employeeId) throws SQLException {
        if (staffRole(conn, employeeId).equals("MARKET_MANAGER")) return;
        try (PreparedStatement stmt = conn.prepareStatement("SELECT EmployeeID FROM StallRepresentative WHERE StallNumber = ? AND EmployeeID = ?")) {
            stmt.setInt(1, stallNumber); stmt.setInt(2, employeeId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("This employee does not work for stall " + stallNumber + ".");
            }
        }
    }

    /**
     * Reads one stall.
     *
     * @param conn        open connection
     * @param stallNumber number of the stall
     * @return the stall
     * @throws IllegalArgumentException if the stall is not found
     * @throws SQLException             if the query fails
     */
    private static Stall readStall(Connection conn, int stallNumber) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT " + STALL_COLUMNS + " FROM Stall s WHERE s.StallNumber = ?")) {
            stmt.setInt(1, stallNumber);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("Stall " + stallNumber + " is not found.");
                return readStall(rs);
            }
        }
    }

    /**
     * Converts the current row of a stall query to a stall.
     *
     * @param rs result set on a stall row
     * @return the stall
     * @throws SQLException if a column cannot be read
     */
    private static Stall readStall(ResultSet rs) throws SQLException {
        Stall stall = new Stall(rs.getInt("StallNumber"), rs.getString("StallName"), rs.getInt("FloorNumber"),
                rs.getDouble("XCoord"), rs.getDouble("YCoord"));
        stall.setPausedSince(Database.time(rs.getTimestamp("PausedSince")));
        return stall;
    }
}
