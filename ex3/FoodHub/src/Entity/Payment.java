package Entity;

import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Entity: the payment of one participant for their part of an order.
 * The external PayMe system handles the money. When PayMe confirms the payment,
 * the system records one {@link PaymentAllocation} for each stall.
 */
public class Payment {
    /** Unique payment ID. Primary key. */
    private final int paymentId;
    /** ID of the paid order. */
    private final int orderId;
    /** ID of the customer who paid. */
    private final int customerId;
    /** Paid amount. */
    private final double amount;
    /** Time of the payment. */
    private final LocalDateTime paymentDate;
    /** Payment status. */
    private PaymentStatus status;
    /** Allocations of the amount to the stalls. Empty until PayMe confirms the payment. */
    private final ArrayList<PaymentAllocation> allocations = new ArrayList<>();

    /**
     * Creates a payment.
     *
     * @param paymentId   unique payment ID
     * @param orderId     ID of the order
     * @param customerId  ID of the customer who pays
     * @param amount      amount to pay
     * @param paymentDate time of the payment
     * @param status      payment status
     */
    public Payment(int paymentId, int orderId, int customerId, double amount, LocalDateTime paymentDate, PaymentStatus status) {
        this.paymentId = paymentId;
        this.orderId = orderId;
        this.customerId = customerId;
        this.amount = amount;
        this.paymentDate = paymentDate;
        this.status = status;
    }

    /** {@return the payment ID} */
    public int getPaymentId() { return paymentId; }
    /** {@return the ID of the paid order} */
    public int getOrderId() { return orderId; }
    /** {@return the ID of the customer who paid} */
    public int getCustomerId() { return customerId; }
    /** {@return the paid amount} */
    public double getAmount() { return amount; }
    /** {@return the time of the payment} */
    public LocalDateTime getPaymentDate() { return paymentDate; }
    /** {@return the payment status} */
    public PaymentStatus getStatus() { return status; }
    /**
     * Sets the payment status.
     *
     * @param status the new status
     */
    public void setStatus(PaymentStatus status) { this.status = status; }
    /** {@return the live list of allocations to the stalls} */
    public ArrayList<PaymentAllocation> getAllocations() { return allocations; }
}
