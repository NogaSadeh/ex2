package Entity;

import java.time.LocalDateTime;

/**
 * Entity: the full refund of one canceled ordered dish to the participant who ordered it.
 * The refund decreases the revenue of the stall in the year of the refund.
 */
public class Refund {
    /** Unique refund ID. Primary key. */
    private final int refundId;
    /** ID of the canceled order item. */
    private final int orderItemId;
    /** ID of the payment that the refund returns money from. */
    private final int paymentId;
    /** Number of the stall of the canceled dish. */
    private final int stallNumber;
    /** Refunded amount (the full price of the item). */
    private final double amount;
    /** Time of the refund. */
    private final LocalDateTime refundDate;

    /**
     * Creates a refund.
     *
     * @param refundId    unique refund ID
     * @param orderItemId ID of the canceled order item
     * @param paymentId   ID of the payment
     * @param stallNumber number of the stall
     * @param amount      refunded amount
     * @param refundDate  time of the refund
     */
    public Refund(int refundId, int orderItemId, int paymentId, int stallNumber, double amount, LocalDateTime refundDate) {
        this.refundId = refundId;
        this.orderItemId = orderItemId;
        this.paymentId = paymentId;
        this.stallNumber = stallNumber;
        this.amount = amount;
        this.refundDate = refundDate;
    }

    /** {@return the refund ID} */
    public int getRefundId() { return refundId; }
    /** {@return the ID of the canceled order item} */
    public int getOrderItemId() { return orderItemId; }
    /** {@return the ID of the payment} */
    public int getPaymentId() { return paymentId; }
    /** {@return the stall number} */
    public int getStallNumber() { return stallNumber; }
    /** {@return the refunded amount} */
    public double getAmount() { return amount; }
    /** {@return the time of the refund} */
    public LocalDateTime getRefundDate() { return refundDate; }
}
