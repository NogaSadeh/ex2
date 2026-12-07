package Entity;

/**
 * Entity: the preparation status of one ordered dish.
 * A dish of a paused stall keeps its status. It continues from this status when the stall resumes.
 */
public enum ItemStatus {
    /** The stall did not start the dish yet. */
    WAITING,
    /** The stall started to prepare the dish. */
    BEING_COOKED,
    /** The dish is ready. */
    READY,
    /** The waiter served the dish. */
    SERVED,
    /** The dish was canceled and refunded. */
    CANCELED;

    /** {@return {@code true} if the dish is not ready yet and is not canceled (WAITING or BEING_COOKED)} */
    public boolean isNotReady() { return this == WAITING || this == BEING_COOKED; }
}
