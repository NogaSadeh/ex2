package Entity;

import java.time.LocalDateTime;

/**
 * Entity: one ordered dish in an order, with its quantity and its preparation status.
 * <p>
 * The participant who added the item is the only participant who can change or remove it.
 * The unit price is the dish price at the time when the dish was added.
 */
public class OrderItem {
    /** Unique order item ID. Primary key. */
    private final int orderItemId;
    /** ID of the order that contains this item. */
    private final int orderId;
    /** ID of the customer who added this item. */
    private final int addedByCustomerId;
    /** ID of the ordered dish. */
    private final int dishId;
    /** Name of the ordered dish. */
    private final String dishName;
    /** Number of the stall that prepares the dish. */
    private final int stallNumber;
    /** Ordered quantity. */
    private int quantity;
    /** Price of one unit of the dish. */
    private final double unitPrice;
    /** Preparation status. */
    private ItemStatus status;
    /** Time when the stall started the dish, or {@code null}. */
    private LocalDateTime startedDate;
    /** Time when the dish became ready, or {@code null}. */
    private LocalDateTime readyDate;

    /**
     * Creates an order item.
     *
     * @param orderItemId       unique order item ID
     * @param orderId           ID of the order
     * @param addedByCustomerId ID of the customer who added the item
     * @param dishId            ID of the dish
     * @param dishName          name of the dish
     * @param stallNumber       number of the stall that prepares the dish
     * @param quantity          ordered quantity
     * @param unitPrice         price of one unit
     * @param status            preparation status
     */
    public OrderItem(int orderItemId, int orderId, int addedByCustomerId, int dishId, String dishName,
                     int stallNumber, int quantity, double unitPrice, ItemStatus status) {
        this.orderItemId = orderItemId;
        this.orderId = orderId;
        this.addedByCustomerId = addedByCustomerId;
        this.dishId = dishId;
        this.dishName = dishName;
        this.stallNumber = stallNumber;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.status = status;
    }

    /** {@return the order item ID} */
    public int getOrderItemId() { return orderItemId; }
    /** {@return the ID of the order that contains this item} */
    public int getOrderId() { return orderId; }
    /** {@return the ID of the customer who added this item} */
    public int getAddedByCustomerId() { return addedByCustomerId; }
    /** {@return the dish ID} */
    public int getDishId() { return dishId; }
    /** {@return the dish name} */
    public String getDishName() { return dishName; }
    /** {@return the number of the stall that prepares the dish} */
    public int getStallNumber() { return stallNumber; }
    /** {@return the ordered quantity} */
    public int getQuantity() { return quantity; }
    /**
     * Sets the ordered quantity.
     *
     * @param quantity the new quantity
     */
    public void setQuantity(int quantity) { this.quantity = quantity; }
    /** {@return the price of one unit} */
    public double getUnitPrice() { return unitPrice; }
    /** {@return the price of this item: quantity × unit price} */
    public double getLineTotal() { return quantity * unitPrice; }
    /** {@return the preparation status} */
    public ItemStatus getStatus() { return status; }
    /**
     * Sets the preparation status.
     *
     * @param status the new status
     */
    public void setStatus(ItemStatus status) { this.status = status; }
    /** {@return the time when the stall started the dish, or {@code null}} */
    public LocalDateTime getStartedDate() { return startedDate; }
    /**
     * Sets the time when the stall started the dish.
     *
     * @param startedDate the start time, or {@code null}
     */
    public void setStartedDate(LocalDateTime startedDate) { this.startedDate = startedDate; }
    /** {@return the time when the dish became ready, or {@code null}} */
    public LocalDateTime getReadyDate() { return readyDate; }
    /**
     * Sets the time when the dish became ready.
     *
     * @param readyDate the ready time, or {@code null}
     */
    public void setReadyDate(LocalDateTime readyDate) { this.readyDate = readyDate; }

    /** {@return the text "quantity × dish name"} */
    @Override
    public String toString() { return quantity + " × " + dishName; }
}
