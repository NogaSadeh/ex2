package Entity;

/**
 * Entity: the status of a payment through the PayMe system.
 */
public enum PaymentStatus {
    /** The system sent the payment request to PayMe and waits for the answer. */
    PENDING,
    /** PayMe confirmed the payment. */
    CONFIRMED,
    /** PayMe refused the payment. */
    FAILED
}
