package Entity;

import java.time.LocalDateTime;

/**
 * Entity: an order that several customers share.
 * <p>
 * The owner creates the group order and shares its unique group code or QR code.
 * Other customers use the code to join. A group order has at most {@value #MAX_PARTICIPANTS}
 * participants, including the owner.
 */
public class GroupOrder extends Order {
    /** Maximum number of participants, including the owner. */
    public static final int MAX_PARTICIPANTS = 5;
    /** Purpose of the order, for example "team lunch", or {@code null}. */
    private final String purpose;
    /** Unique group code that other customers use to join. */
    private final String groupCode;
    /** Path of the QR code image, relative to the database folder. */
    private final String qrImagePath;

    /**
     * Creates a group order.
     *
     * @param orderId         unique order ID
     * @param ownerCustomerId ID of the owner
     * @param orderDate       time of creation
     * @param status          order status
     * @param purpose         purpose of the order, or {@code null}
     * @param groupCode       unique group code
     * @param qrImagePath     path of the QR code image
     */
    public GroupOrder(int orderId, int ownerCustomerId, LocalDateTime orderDate, OrderStatus status,
                      String purpose, String groupCode, String qrImagePath) {
        super(orderId, ownerCustomerId, orderDate, status);
        this.purpose = purpose;
        this.groupCode = groupCode;
        this.qrImagePath = qrImagePath;
    }

    /** {@return the purpose, or {@code null}} */
    public String getPurpose() { return purpose; }
    /** {@return the unique group code} */
    public String getGroupCode() { return groupCode; }
    /** {@return the path of the QR code image, relative to the database folder} */
    public String getQrImagePath() { return qrImagePath; }
    /** {@return {@code true} if the group has fewer than {@value #MAX_PARTICIPANTS} participants} */
    public boolean canJoin() { return getParticipants().size() < MAX_PARTICIPANTS; }

    /** {@return {@code true}: this is a group order} */
    @Override
    public boolean isGroupOrder() { return true; }

    /** {@return the text "Group order number: purpose (status)"} */
    @Override
    public String toString() {
        return "Group order " + getOrderId() + (purpose == null || purpose.isBlank() ? "" : ": " + purpose) + " (" + getStatus() + ")";
    }
}
