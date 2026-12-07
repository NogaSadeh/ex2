package Entity;

/**
 * Entity: the status of an order in its lifecycle.
 * <p>
 * {@code OPENED} → {@code ORDERED} (submitted) → {@code BEING_COOKED} → {@code READY_TO_BE_SERVED}
 * (the waiter is called) → {@code SERVED} (the order is closed).
 * An order whose dishes are all canceled becomes {@code CANCELED}.
 */
public enum OrderStatus {
    /** The order is open. Participants can add, change and remove their dishes. */
    OPENED,
    /** The owner submitted the order. The dishes were sent to the stalls. */
    ORDERED,
    /** At least one stall started or finished a dish of the order. */
    BEING_COOKED,
    /** All dishes that are not canceled are ready. A waiter was called. */
    READY_TO_BE_SERVED,
    /** The waiter served the dishes. The order is closed. */
    SERVED,
    /** All dishes of the order were canceled. */
    CANCELED
}
