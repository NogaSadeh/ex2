package Entity;

/**
 * Entity: the part of a confirmed payment that goes to one stall.
 * The market management uses the allocations to track the revenue of each stall.
 */
public class PaymentAllocation {
    /** Unique allocation ID. Primary key. */
    private final int allocationId;
    /** ID of the payment. */
    private final int paymentId;
    /** Number of the stall that receives this part. */
    private final int stallNumber;
    /** Amount for the stall. */
    private final double amount;

    /**
     * Creates a payment allocation.
     *
     * @param allocationId unique allocation ID
     * @param paymentId    ID of the payment
     * @param stallNumber  number of the stall
     * @param amount       amount for the stall
     */
    public PaymentAllocation(int allocationId, int paymentId, int stallNumber, double amount) {
        this.allocationId = allocationId;
        this.paymentId = paymentId;
        this.stallNumber = stallNumber;
        this.amount = amount;
    }

    /** {@return the allocation ID} */
    public int getAllocationId() { return allocationId; }
    /** {@return the payment ID} */
    public int getPaymentId() { return paymentId; }
    /** {@return the stall number} */
    public int getStallNumber() { return stallNumber; }
    /** {@return the amount for the stall} */
    public double getAmount() { return amount; }
}
