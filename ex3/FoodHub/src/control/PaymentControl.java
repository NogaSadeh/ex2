package control;

import Entity.Customer;
import Entity.Order;
import Entity.OrderItem;
import Entity.OrderStatus;
import Entity.Payment;
import Entity.PaymentStatus;
import Entity.Refund;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Control class (singleton) for payments and refunds.
 * <p>
 * Each participant pays their own part of the bill through the external PayMe system.
 * When PayMe confirms a payment, the system records the allocation of the amount to each stall
 * and emails a receipt. Canceled dishes are fully refunded to the participant who ordered them.
 */
public class PaymentControl {
    /** The single instance of this class. */
    private static final PaymentControl instance = new PaymentControl();
    /** Inserts a payment. */
    static final String SQL_INS_PAYMENT =
            "INSERT INTO Payment (PaymentID, OrderID, CustomerID, Amount, PaymentDate, PaymentStatus) VALUES (?, ?, ?, ?, ?, 'PENDING')";
    /** Inserts a payment allocation. */
    static final String SQL_INS_ALLOCATION =
            "INSERT INTO PaymentAllocation (AllocationID, PaymentID, StallNumber, Amount) VALUES (?, ?, ?, ?)";
    /** Inserts a refund. */
    static final String SQL_INS_REFUND =
            "INSERT INTO Refund (RefundID, OrderItemID, PaymentID, StallNumber, Amount, RefundDate) VALUES (?, ?, ?, ?, ?, ?)";
    /** Date format in receipts. */
    private static final DateTimeFormatter RECEIPT_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    /** The PayMe system. */
    private IPayMeService payMe = new MockPayMeService();
    /** The email service for receipts. */
    private IEmailService email = new MockEmailService();

    /** Singleton: use {@link #getInstance()}. */
    private PaymentControl() {}
    /** {@return the single instance of this class} */
    public static PaymentControl getInstance() { return instance; }

    /**
     * Sets the PayMe system.
     *
     * @param payMe the PayMe service
     */
    public void setPayMeService(IPayMeService payMe) { this.payMe = payMe; }

    /**
     * Sets the email service.
     *
     * @param email the email service
     */
    public void setEmailService(IEmailService email) { this.email = email; }

    /**
     * Pays the part of the bill of one participant: the price of the dishes that this participant ordered.
     * <ol>
     *   <li>The system records a {@code PENDING} payment and sends the customer details and the amount to PayMe.</li>
     *   <li>If PayMe confirms, the payment becomes {@code CONFIRMED}, the system records one allocation for each
     *       stall, and it emails a receipt. If PayMe refuses, the payment becomes {@code FAILED}.</li>
     * </ol>
     * After the confirmation, the participant cannot change their dishes.
     *
     * @param orderId    ID of the order
     * @param customerId ID of the participant who pays
     * @return the payment, with the status {@code CONFIRMED} or {@code FAILED}
     * @throws IllegalArgumentException if the order is not open, the customer is not a participant,
     *                                  has nothing to pay, or already paid
     * @throws IllegalStateException    if a database error occurs, PayMe cannot be reached, or the receipt cannot be sent
     */
    public Payment payShare(int orderId, int customerId) {
        Payment pending = Database.transaction(conn -> {
            Order order = OrderControl.readOrder(conn, orderId);
            if (order.getStatus() != OrderStatus.OPENED) throw new IllegalArgumentException("The order is already submitted.");
            if (!order.isParticipant(customerId)) throw new IllegalArgumentException("You are not a participant of this order.");
            if (order.getItemsOf(customerId).isEmpty()) throw new IllegalArgumentException("You have no dishes in this order. There is nothing to pay.");
            if (order.hasPaid(customerId)) throw new IllegalArgumentException("You already paid your part.");
            BigDecimal amount = share(order.getItemsOf(customerId));
            int paymentId = Database.nextId(conn, "Payment", "PaymentID");
            LocalDateTime now = LocalDateTime.now();
            try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_PAYMENT)) {
                stmt.setInt(1, paymentId); stmt.setInt(2, orderId); stmt.setInt(3, customerId);
                stmt.setBigDecimal(4, amount); stmt.setTimestamp(5, Timestamp.valueOf(now));
                stmt.executeUpdate();
            }
            return new Payment(paymentId, orderId, customerId, amount.doubleValue(), now, PaymentStatus.PENDING);
        });
        Customer customer = readCustomer(customerId);
        boolean confirmed;
        try {
            confirmed = payMe.requestPayment(customer, pending.getAmount(), pending.getPaymentId());
        } catch (RuntimeException e) {
            setStatus(pending, PaymentStatus.FAILED);
            throw new IllegalStateException("PayMe is not available. Try again later. " + e.getMessage(), e);
        }
        if (!confirmed) {
            setStatus(pending, PaymentStatus.FAILED);
            return pending;
        }
        Order order = Database.transaction(conn -> {
            setStatus(conn, pending.getPaymentId(), PaymentStatus.CONFIRMED);
            Order current = OrderControl.readOrder(conn, orderId);
            for (Map.Entry<Integer, BigDecimal> part : sharePerStall(current.getItemsOf(customerId)).entrySet()) {
                try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_ALLOCATION)) {
                    stmt.setInt(1, Database.nextId(conn, "PaymentAllocation", "AllocationID")); stmt.setInt(2, pending.getPaymentId());
                    stmt.setInt(3, part.getKey()); stmt.setBigDecimal(4, part.getValue());
                    stmt.executeUpdate();
                }
            }
            return OrderControl.readOrder(conn, orderId);
        });
        Payment payment = order.getPayments().stream().filter(p -> p.getPaymentId() == pending.getPaymentId()).findFirst().orElseThrow();
        try {
            email.send(customer, "FoodHub Market receipt for order " + orderId, receipt(customer, order, payment));
        } catch (RuntimeException e) {
            throw new IllegalStateException("PayMe confirmed the payment, but the receipt email failed. " + e.getMessage(), e);
        }
        return payment;
    }

    /**
     * Makes the receipt text: the customer details, the ordered dishes with their prices, and the total amount.
     *
     * @param customer the customer who paid
     * @param order    the order
     * @param payment  the confirmed payment
     * @return the receipt text
     */
    String receipt(Customer customer, Order order, Payment payment) {
        StringBuilder text = new StringBuilder("FoodHub Market - Receipt\n\n");
        text.append("Customer: ").append(customer.getFullName()).append('\n')
            .append("Phone: ").append(customer.getPhoneNumber()).append('\n')
            .append("Email: ").append(customer.getEmail()).append('\n')
            .append("Order: ").append(order.getOrderId()).append('\n')
            .append("Payment: ").append(payment.getPaymentId()).append(", ").append(RECEIPT_TIME.format(payment.getPaymentDate())).append("\n\n");
        for (OrderItem item : order.getItemsOf(customer.getCustomerId())) {
            text.append(String.format("%-40s %3d x %8.2f = %9.2f%n", item.getDishName(), item.getQuantity(), item.getUnitPrice(), item.getLineTotal()));
        }
        text.append(String.format("%nTotal: %.2f%n", payment.getAmount()));
        return text.toString();
    }

    /**
     * Records the full refund of a canceled dish to the participant who ordered it.
     * The refund comes from the confirmed payment of this participant for the order.
     *
     * @param conn connection of the current transaction
     * @param item the canceled dish
     * @param now  time of the refund
     * @return the refund, or {@code null} if the participant has no confirmed payment for the order
     * @throws SQLException if a database error occurs
     */
    static Refund recordRefund(Connection conn, OrderItem item, LocalDateTime now) throws SQLException {
        int paymentId;
        try (PreparedStatement stmt = conn.prepareStatement(
                "SELECT MAX(PaymentID) FROM Payment WHERE OrderID = ? AND CustomerID = ? AND PaymentStatus = 'CONFIRMED'")) {
            stmt.setInt(1, item.getOrderId()); stmt.setInt(2, item.getAddedByCustomerId());
            try (ResultSet rs = stmt.executeQuery()) { rs.next(); paymentId = rs.getInt(1); if (rs.wasNull()) return null; }
        }
        BigDecimal amount = BigDecimal.valueOf(item.getUnitPrice()).multiply(BigDecimal.valueOf(item.getQuantity()));
        int refundId = Database.nextId(conn, "Refund", "RefundID");
        try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_REFUND)) {
            stmt.setInt(1, refundId); stmt.setInt(2, item.getOrderItemId()); stmt.setInt(3, paymentId);
            stmt.setInt(4, item.getStallNumber()); stmt.setBigDecimal(5, amount); stmt.setTimestamp(6, Timestamp.valueOf(now));
            stmt.executeUpdate();
        }
        return new Refund(refundId, item.getOrderItemId(), paymentId, item.getStallNumber(), amount.doubleValue(), now);
    }

    /**
     * Sends recorded refunds to PayMe. Call this after the transaction that recorded them commits.
     *
     * @param refunds the refunds
     * @throws IllegalStateException if a database error occurs
     */
    void sendRefunds(List<Refund> refunds) {
        for (Refund refund : refunds) {
            Customer customer = Database.transaction(conn -> {
                try (PreparedStatement stmt = conn.prepareStatement("SELECT CustomerID FROM Payment WHERE PaymentID = ?")) {
                    stmt.setInt(1, refund.getPaymentId());
                    try (ResultSet rs = stmt.executeQuery()) { rs.next(); return CustomerControl.readById(conn, rs.getInt(1)); }
                }
            });
            payMe.refund(customer, refund.getAmount(), refund.getRefundId());
        }
    }

    /**
     * Calculates the price of a list of dishes, exactly (as currency).
     *
     * @param items the dishes
     * @return the sum of quantity × unit price
     */
    private static BigDecimal share(List<OrderItem> items) {
        return sharePerStall(items).values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /**
     * Calculates the price of a list of dishes for each stall.
     *
     * @param items the dishes
     * @return the amount for each stall number, ordered by stall number
     */
    private static Map<Integer, BigDecimal> sharePerStall(List<OrderItem> items) {
        Map<Integer, BigDecimal> parts = new TreeMap<>();
        for (OrderItem item : items) {
            BigDecimal price = BigDecimal.valueOf(item.getUnitPrice()).multiply(BigDecimal.valueOf(item.getQuantity()));
            parts.merge(item.getStallNumber(), price, BigDecimal::add);
        }
        return parts;
    }

    /**
     * Reads a customer.
     *
     * @param customerId ID of the customer
     * @return the customer
     */
    private Customer readCustomer(int customerId) {
        return Database.transaction(conn -> CustomerControl.readById(conn, customerId));
    }

    /**
     * Sets the status of a payment in its own transaction, and in the payment object.
     *
     * @param payment the payment
     * @param status  the new status
     */
    private void setStatus(Payment payment, PaymentStatus status) {
        Database.transaction(conn -> { setStatus(conn, payment.getPaymentId(), status); return true; });
        payment.setStatus(status);
    }

    /**
     * Sets the status of a payment.
     *
     * @param conn      connection of the current transaction
     * @param paymentId ID of the payment
     * @param status    the new status
     * @throws SQLException if a database error occurs
     */
    private static void setStatus(Connection conn, int paymentId, PaymentStatus status) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("UPDATE Payment SET PaymentStatus = ? WHERE PaymentID = ?")) {
            stmt.setString(1, status.name()); stmt.setInt(2, paymentId); stmt.executeUpdate();
        }
    }
}
