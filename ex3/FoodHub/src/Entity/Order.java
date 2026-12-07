package Entity;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Entity: a customer order (table {@code CustomerOrder}). An order can contain dishes from different stalls.
 * <p>
 * An individual order has one participant: its owner. A {@link GroupOrder} can have up to five participants.
 * Each participant pays their own part of the bill. The owner can submit the order only after
 * all participants paid their parts.
 */
public class Order {
    /** Unique order ID. Primary key. */
    private final int orderId;
    /** ID of the customer who created the order (the owner). */
    private final int ownerCustomerId;
    /** Time when the order was created. */
    private final LocalDateTime orderDate;
    /** Order status. */
    private OrderStatus status;
    /** Time when the owner submitted the order, or {@code null} if it is still open. The 30-minute preparation limit starts here. */
    private LocalDateTime submittedDate;
    /** The participants. For an individual order, only the owner. */
    private final ArrayList<Customer> participants = new ArrayList<>();
    /** The ordered dishes of all participants. */
    private final ArrayList<OrderItem> items = new ArrayList<>();
    /** The payments of the participants. */
    private final ArrayList<Payment> payments = new ArrayList<>();

    /**
     * Creates an order.
     *
     * @param orderId         unique order ID
     * @param ownerCustomerId ID of the owner
     * @param orderDate       time of creation
     * @param status          order status
     */
    public Order(int orderId, int ownerCustomerId, LocalDateTime orderDate, OrderStatus status) {
        this.orderId = orderId;
        this.ownerCustomerId = ownerCustomerId;
        this.orderDate = orderDate;
        this.status = status;
    }

    /** {@return the order ID} */
    public int getOrderId() { return orderId; }
    /** {@return the ID of the owner} */
    public int getOwnerCustomerId() { return ownerCustomerId; }
    /** {@return the time of creation} */
    public LocalDateTime getOrderDate() { return orderDate; }
    /** {@return the order status} */
    public OrderStatus getStatus() { return status; }
    /**
     * Sets the order status.
     *
     * @param status the new status
     */
    public void setStatus(OrderStatus status) { this.status = status; }
    /** {@return the submission time, or {@code null} if the order is not submitted} */
    public LocalDateTime getSubmittedDate() { return submittedDate; }
    /**
     * Sets the submission time.
     *
     * @param submittedDate the submission time, or {@code null}
     */
    public void setSubmittedDate(LocalDateTime submittedDate) { this.submittedDate = submittedDate; }
    /** {@return the live list of participants} */
    public ArrayList<Customer> getParticipants() { return participants; }
    /** {@return the live list of ordered dishes} */
    public ArrayList<OrderItem> getItems() { return items; }
    /** {@return the live list of payments} */
    public ArrayList<Payment> getPayments() { return payments; }

    /**
     * Checks whether a customer is a participant of the order.
     *
     * @param customerId ID of the customer
     * @return {@code true} if the customer is a participant
     */
    public boolean isParticipant(int customerId) {
        return participants.stream().anyMatch(c -> c.getCustomerId() == customerId);
    }

    /**
     * Gets the dishes that one participant ordered.
     *
     * @param customerId ID of the participant
     * @return the items that this participant added
     */
    public ArrayList<OrderItem> getItemsOf(int customerId) {
        ArrayList<OrderItem> own = new ArrayList<>();
        for (OrderItem item : items) if (item.getAddedByCustomerId() == customerId) own.add(item);
        return own;
    }

    /**
     * Calculates the part of the bill of one participant: the price of the dishes that they ordered.
     *
     * @param customerId ID of the participant
     * @return the sum of the participant's item prices
     */
    public double getShareOf(int customerId) {
        return getItemsOf(customerId).stream().mapToDouble(OrderItem::getLineTotal).sum();
    }

    /** {@return the total price of all ordered dishes} */
    public double getTotal() { return items.stream().mapToDouble(OrderItem::getLineTotal).sum(); }

    /**
     * Checks whether a participant paid their part. A participant without dishes has nothing to pay.
     *
     * @param customerId ID of the participant
     * @return {@code true} if PayMe confirmed a payment of the participant, or the participant has no dishes
     */
    public boolean hasPaid(int customerId) {
        return getItemsOf(customerId).isEmpty() || payments.stream()
                .anyMatch(p -> p.getCustomerId() == customerId && p.getStatus() == PaymentStatus.CONFIRMED);
    }

    /** {@return {@code true} if all participants paid their parts} */
    public boolean isFullyPaid() {
        return participants.stream().allMatch(c -> hasPaid(c.getCustomerId()));
    }

    /** {@return {@code false}: this is an individual order} */
    public boolean isGroupOrder() { return false; }

    /** {@return the text "Order number (status)"} */
    @Override
    public String toString() { return "Order " + orderId + " (" + status + ")"; }

    /**
     * Two orders are equal when they have the same order ID.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is an order with the same ID
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof Order && orderId == ((Order) obj).orderId;
    }

    /** {@return a hash code based on the order ID} */
    @Override
    public int hashCode() { return Integer.hashCode(orderId); }
}
