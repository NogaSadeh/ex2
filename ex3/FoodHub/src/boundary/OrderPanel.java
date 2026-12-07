package boundary;

import Entity.Customer;
import Entity.GroupOrder;
import Entity.Order;
import Entity.OrderItem;
import Entity.OrderStatus;
import Entity.PaymentStatus;
import control.Consts;
import control.CustomerControl;
import control.OrderControl;
import control.PaymentControl;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Image;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the "Customer orders" tab of the FoodHub app.
 * <p>
 * The customer signs in with their phone number (and registers if the number is new).
 * The customer can then create an individual or a group order, join a group order with its code
 * or QR code, add, change and remove their own dishes, see their part of the bill, pay it through
 * PayMe, and (as the owner) submit the order. After the submission, the tab shows the progress of each dish.
 */
class OrderPanel extends JPanel implements FoodHubApp.LiveView {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for orders. */
    private final OrderControl orders = OrderControl.getInstance();
    /** Phone number field. */
    private final JTextField phone = new JTextField(14);
    /** Shows the signed-in customer. */
    private final JLabel signedIn = new JLabel("Not signed in.");
    /** Orders of the customer. */
    private final DefaultListModel<Order> orderModel = new DefaultListModel<>();
    /** List of the orders of the customer. */
    private final JList<Order> orderList = new JList<>(orderModel);
    /** Order summary. */
    private final JLabel summary = new JLabel();
    /** QR code of a group order. */
    private final JLabel qr = new JLabel();
    /** Participants: name, part of the bill, paid. */
    private final DefaultTableModel participantModel = FoodHubApp.readOnlyModel("Participant", "Part of the bill", "Paid");
    /** Ordered dishes. */
    private final DefaultTableModel itemModel = FoodHubApp.readOnlyModel("Dish", "Stall", "Quantity", "Unit price", "Price", "Ordered by", "Status");
    /** Table of ordered dishes. */
    private final JTable itemTable = FoodHubApp.table(itemModel, "Ordered dishes");
    /** The items in the rows of {@link #itemTable}. */
    private final ArrayList<OrderItem> shownItems = new ArrayList<>();
    /** Tells the customer what to do next. */
    private final JLabel hint = new JLabel();
    /** Action buttons. */
    private final JButton newOrder = new JButton("New order"), newGroup = new JButton("New group order"),
            joinCode = new JButton("Join with code"), joinQr = new JButton("Join with QR image"),
            addDish = new JButton("Add dishes..."), change = new JButton("Change quantity"), remove = new JButton("Remove dish"),
            pay = new JButton("Pay my part"), submit = new JButton("Submit order"), refresh = new JButton("Refresh");
    /** The signed-in customer, or {@code null}. */
    private Customer customer;
    /** The selected order, or {@code null}. */
    private Order current;
    /** {@code true} while the code changes the order list, so that the listener ignores these changes. */
    private boolean loading;

    /**
     * Creates the tab.
     *
     * @param app the main window
     */
    OrderPanel(FoodHubApp app) {
        super(new BorderLayout(12, 12));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(top, "Phone number", phone);
        JButton signIn = new JButton("Sign in");
        top.add(signIn);
        top.add(Box.createHorizontalStrut(16));
        top.add(signedIn);
        add(top, BorderLayout.NORTH);

        JPanel left = new JPanel(new BorderLayout(6, 6));
        orderList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        orderList.getAccessibleContext().setAccessibleName("My orders");
        left.add(new JLabel("My orders"), BorderLayout.NORTH);
        left.add(new JScrollPane(orderList), BorderLayout.CENTER);
        JPanel create = new JPanel(new GridLayout(0, 1, 4, 4));
        create.add(newOrder); create.add(newGroup); create.add(joinCode); create.add(joinQr);
        left.add(create, BorderLayout.SOUTH);
        left.setPreferredSize(new Dimension(260, 400));

        JPanel center = new JPanel(new BorderLayout(8, 8));
        JPanel header = new JPanel(new BorderLayout(8, 8));
        summary.setVerticalAlignment(SwingConstants.TOP);
        header.add(summary, BorderLayout.CENTER);
        qr.setPreferredSize(new Dimension(130, 130));
        qr.getAccessibleContext().setAccessibleName("QR code of the group order");
        header.add(qr, BorderLayout.EAST);
        JTable participants = FoodHubApp.table(participantModel, "Participants");
        JScrollPane participantScroll = new JScrollPane(participants);
        participantScroll.setPreferredSize(new Dimension(300, 110));
        header.add(participantScroll, BorderLayout.SOUTH);
        center.add(header, BorderLayout.NORTH);
        center.add(new JScrollPane(itemTable), BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout(4, 4));
        hint.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        south.add(hint, BorderLayout.NORTH);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        actions.add(refresh); actions.add(addDish); actions.add(change); actions.add(remove); actions.add(pay); actions.add(submit);
        south.add(actions, BorderLayout.SOUTH);
        center.add(south, BorderLayout.SOUTH);

        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, center);
        split.setDividerLocation(270);
        add(split, BorderLayout.CENTER);

        signIn.addActionListener(e -> app.perform(this::signIn));
        phone.addActionListener(e -> app.perform(this::signIn));
        orderList.addListSelectionListener(e -> {
            if (!loading && !e.getValueIsAdjusting()) show(orderList.getSelectedValue());
        });
        itemTable.getSelectionModel().addListSelectionListener(e -> updateButtons());
        newOrder.addActionListener(e -> app.perform(() -> app.runTask("Creating the order...",
                () -> orders.createOrder(customer.getCustomerId()), order -> {
                    loadOrders(order.getOrderId());
                    app.setStatus("Order " + order.getOrderId() + " is open. Add dishes from any stall.");
                })));
        newGroup.addActionListener(e -> app.perform(this::createGroupOrder));
        joinCode.addActionListener(e -> app.perform(() -> {
            String code = JOptionPane.showInputDialog(app, "Enter the group code that the owner shared with you:", "Join a group order", JOptionPane.QUESTION_MESSAGE);
            if (code != null) join(code);
        }));
        joinQr.addActionListener(e -> app.perform(() -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Select the QR code image of the group order");
            chooser.setFileFilter(new FileNameExtensionFilter("Images", "png", "jpg", "jpeg", "gif", "bmp"));
            if (chooser.showOpenDialog(app) == JFileChooser.APPROVE_OPTION) join(orders.readGroupCode(chooser.getSelectedFile().toPath()));
        }));
        addDish.addActionListener(e -> app.perform(() -> {
            AddDishDialog dialog = new AddDishDialog(app, current.getOrderId(), customer.getCustomerId());
            dialog.setVisible(true);
            if (dialog.isChanged()) reload();
        }));
        change.addActionListener(e -> app.perform(this::changeQuantity));
        remove.addActionListener(e -> app.perform(() -> {
            OrderItem item = selectedItem();
            if (JOptionPane.showConfirmDialog(app, "Remove " + item + " from the order?", "Remove dish", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            app.runTask("Removing the dish...", () -> { orders.removeItem(item.getOrderItemId(), customer.getCustomerId()); return true; }, ok -> reload());
        }));
        pay.addActionListener(e -> app.perform(this::pay));
        submit.addActionListener(e -> app.perform(() -> {
            if (JOptionPane.showConfirmDialog(app, "Submit the order to the stalls? After this, nobody can change the dishes.",
                    "Submit order", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            app.runTask("Submitting the order...", () -> orders.submitOrder(current.getOrderId(), customer.getCustomerId()), order -> {
                loadOrders(order.getOrderId());
                JOptionPane.showMessageDialog(app, "The order was sent to the stalls. It is now in preparation.\n"
                        + "Each dish must be ready within " + Consts.PREPARATION_LIMIT_MINUTES + " minutes, or it is canceled and fully refunded.",
                        "Order in preparation", JOptionPane.INFORMATION_MESSAGE);
            });
        }));
        refresh.addActionListener(e -> reload());
        show(null);
    }

    /** Finds the customer by phone number. If the number is new, the customer can register. */
    private void signIn() {
        String number = phone.getText();
        app.runTask("Finding the customer...", () -> CustomerControl.getInstance().findByPhone(number), found -> {
            if (found != null) { setCustomer(found); return; }
            if (JOptionPane.showConfirmDialog(app, "No customer has the phone number " + number.trim() + ". Do you want to register?",
                    "New customer", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return;
            register(number.trim());
        });
    }

    /**
     * Asks for the details of a new customer and registers the customer.
     *
     * @param number the phone number of the new customer
     */
    private void register(String number) {
        JTextField first = new JTextField(20), last = new JTextField(20), email = new JTextField(20);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        FoodHubApp.label(form, "Phone number", new JLabel(number));
        FoodHubApp.label(form, "First name", first);
        FoodHubApp.label(form, "Last name", last);
        FoodHubApp.label(form, "Email", email);
        if (JOptionPane.showConfirmDialog(app, form, "Register", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return;
        Customer created = new Customer(0, first.getText(), last.getText(), number, email.getText());
        app.runTask("Registering...", () -> CustomerControl.getInstance().register(created), this::setCustomer);
    }

    /**
     * Signs in a customer and loads their orders.
     *
     * @param signed the customer
     */
    private void setCustomer(Customer signed) {
        customer = signed;
        signedIn.setText("Signed in: " + signed.getFullName() + " (" + signed.getEmail() + ")");
        loadOrders(0);
    }

    /** Asks for the purpose and creates a group order. Then it shows the group code to share. */
    private void createGroupOrder() {
        String purpose = JOptionPane.showInputDialog(app, "Purpose of the group order (optional), for example: team lunch, birthday celebration:",
                "New group order", JOptionPane.QUESTION_MESSAGE);
        if (purpose == null) return;
        app.runTask("Creating the group order...", () -> orders.createGroupOrder(customer.getCustomerId(), purpose), order -> {
            loadOrders(order.getOrderId());
            JOptionPane.showMessageDialog(app, "Share the group code " + order.getGroupCode() + " or the QR code with up to "
                    + (GroupOrder.MAX_PARTICIPANTS - 1) + " other customers.\nThe QR image is in: " + orders.getQrImage(order),
                    "Group order created", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    /**
     * Joins a group order with its code.
     *
     * @param code the group code
     */
    private void join(String code) {
        app.runTask("Joining the group order...", () -> orders.joinGroupOrder(code, customer.getCustomerId()), order -> {
            loadOrders(order.getOrderId());
            app.setStatus("You joined group order " + order.getOrderId() + ". Add your dishes.");
        });
    }

    /** Asks for a new quantity of the selected dish and saves it. */
    private void changeQuantity() {
        OrderItem item = selectedItem();
        JSpinner spinner = new JSpinner(new SpinnerNumberModel(item.getQuantity(), 1, Consts.MAX_QUANTITY, 1));
        if (JOptionPane.showConfirmDialog(app, spinner, "Quantity of " + item.getDishName(), JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        int quantity = (Integer) spinner.getValue();
        app.runTask("Changing the quantity...", () -> { orders.updateItemQuantity(item.getOrderItemId(), customer.getCustomerId(), quantity); return true; }, ok -> reload());
    }

    /** Pays the part of the customer through PayMe, after the customer confirms. */
    private void pay() {
        double share = current.getShareOf(customer.getCustomerId());
        if (JOptionPane.showConfirmDialog(app, String.format("Pay %.2f through PayMe?%nAfter the payment, you cannot change your dishes.", share),
                "Pay my part", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        int orderId = current.getOrderId();
        app.runTask("Waiting for PayMe...", () -> PaymentControl.getInstance().payShare(orderId, customer.getCustomerId()), payment -> {
            reload();
            if (payment.getStatus() == PaymentStatus.CONFIRMED) {
                JOptionPane.showMessageDialog(app, String.format("PayMe confirmed your payment of %.2f.%nThe receipt was sent to %s.",
                        payment.getAmount(), customer.getEmail()), "Payment confirmed", JOptionPane.INFORMATION_MESSAGE);
            } else {
                JOptionPane.showMessageDialog(app, "PayMe refused the payment. Check your PayMe account and try again.", "Payment refused", JOptionPane.WARNING_MESSAGE);
            }
        });
    }

    /** Reloads the orders of the customer and keeps the selected order. */
    private void reload() { loadOrders(current == null ? 0 : current.getOrderId()); }

    /**
     * Loads the orders of the customer.
     *
     * @param selectId ID of the order to select, or 0 to select the first order
     */
    private void loadOrders(int selectId) {
        int customerId = customer.getCustomerId();
        app.runTask("Loading your orders...", () -> orders.getOrdersOfCustomer(customerId), list -> fill(list, selectId));
    }

    /** {@inheritDoc} Reloads the orders in the background and keeps the selected order and dish. */
    @Override
    public void refreshQuietly() {
        if (customer == null) return;
        int customerId = customer.getCustomerId();
        int selectId = current == null ? 0 : current.getOrderId();
        app.runQuietly(() -> orders.getOrdersOfCustomer(customerId), list -> { if (customer != null && customer.getCustomerId() == customerId) fill(list, selectId); });
    }

    /**
     * Shows a list of orders and selects one.
     *
     * @param list     the orders
     * @param selectId ID of the order to select, or 0 to select the first order
     */
    private void fill(List<Order> list, int selectId) {
        loading = true;
        orderModel.clear();
        for (Order order : list) orderModel.addElement(order);
        Order select = list.stream().filter(o -> o.getOrderId() == selectId).findFirst().orElse(list.isEmpty() ? null : list.get(0));
        orderList.setSelectedValue(select, true);
        loading = false;
        show(select);
    }

    /**
     * Shows an order: summary, QR code, participants, dishes, next step and the possible actions.
     *
     * @param order the order, or {@code null}
     */
    private void show(Order order) {
        int selectedItem = current != null && order != null && current.getOrderId() == order.getOrderId() && itemTable.getSelectedRow() >= 0
                ? shownItems.get(itemTable.getSelectedRow()).getOrderItemId() : 0;
        current = order;
        participantModel.setRowCount(0);
        itemModel.setRowCount(0);
        shownItems.clear();
        qr.setIcon(null);
        if (order == null) {
            summary.setText(customer == null ? "<html><b>Sign in with your phone number to order.</b></html>" : "<html><b>No order selected.</b></html>");
            updateButtons();
            return;
        }
        StringBuilder text = new StringBuilder("<html><b style='font-size:120%'>").append(order.isGroupOrder() ? "Group order " : "Order ")
                .append(order.getOrderId()).append("</b> &nbsp; Status: <b>").append(statusText(order.getStatus())).append("</b><br>");
        if (order instanceof GroupOrder group) {
            if (group.getPurpose() != null) text.append("Purpose: ").append(escape(group.getPurpose())).append("<br>");
            text.append("Group code: <b>").append(group.getGroupCode()).append("</b> (").append(group.getParticipants().size())
                .append(" of ").append(GroupOrder.MAX_PARTICIPANTS).append(" participants)<br>");
            try {
                Path image = orders.getQrImage(group);
                qr.setIcon(new ImageIcon(new ImageIcon(image.toString()).getImage().getScaledInstance(128, 128, Image.SCALE_SMOOTH)));
            } catch (IllegalStateException e) { qr.setText("No QR image"); }
        }
        text.append("Created: ").append(FoodHubApp.format(order.getOrderDate()));
        if (order.getSubmittedDate() != null) text.append(" &nbsp; Submitted: ").append(FoodHubApp.format(order.getSubmittedDate()));
        text.append("<br>My part of the bill: <b>").append(String.format("%.2f", order.getShareOf(customer.getCustomerId())))
            .append("</b> &nbsp; Order total: ").append(String.format("%.2f", order.getTotal())).append("</html>");
        summary.setText(text.toString());
        for (Customer participant : order.getParticipants()) {
            String name = participant.getFullName() + (participant.getCustomerId() == order.getOwnerCustomerId() ? " (owner)" : "")
                    + (participant.equals(customer) ? " - you" : "");
            participantModel.addRow(new Object[] {name, String.format("%.2f", order.getShareOf(participant.getCustomerId())),
                    order.getItemsOf(participant.getCustomerId()).isEmpty() ? "Nothing to pay" : order.hasPaid(participant.getCustomerId()) ? "Paid" : "Not paid"});
        }
        for (OrderItem item : order.getItems()) {
            shownItems.add(item);
            itemModel.addRow(new Object[] {item.getDishName(), item.getStallNumber(), item.getQuantity(), String.format("%.2f", item.getUnitPrice()),
                    String.format("%.2f", item.getLineTotal()), nameOf(order, item.getAddedByCustomerId()),
                    order.getSubmittedDate() == null ? "In the order" : itemText(item)});
            if (item.getOrderItemId() == selectedItem) itemTable.setRowSelectionInterval(shownItems.size() - 1, shownItems.size() - 1);
        }
        updateButtons();
    }

    /** Enables the actions that the rules allow, and shows the next step. */
    private void updateButtons() {
        boolean signed = customer != null;
        newOrder.setEnabled(signed); newGroup.setEnabled(signed); joinCode.setEnabled(signed); joinQr.setEnabled(signed);
        refresh.setEnabled(signed);
        boolean open = signed && current != null && current.getStatus() == OrderStatus.OPENED && current.isParticipant(customer.getCustomerId());
        boolean paid = open && current.getPayments().stream().anyMatch(p -> p.getCustomerId() == customer.getCustomerId() && p.getStatus() == PaymentStatus.CONFIRMED);
        boolean mine = itemTable.getSelectedRow() >= 0 && shownItems.get(itemTable.getSelectedRow()).getAddedByCustomerId() == (signed ? customer.getCustomerId() : -1);
        addDish.setEnabled(open && !paid);
        change.setEnabled(open && !paid && mine);
        remove.setEnabled(open && !paid && mine);
        pay.setEnabled(open && !paid && !current.getItemsOf(customer.getCustomerId()).isEmpty());
        submit.setEnabled(open && current.getOwnerCustomerId() == customer.getCustomerId() && !current.getItems().isEmpty() && current.isFullyPaid());
        hint.setText("<html><b>Next step:</b> " + nextStep(paid) + "</html>");
    }

    /**
     * Describes the next step for the customer.
     *
     * @param paid {@code true} if the customer paid their part of the selected order
     * @return the text
     */
    private String nextStep(boolean paid) {
        if (customer == null) return "enter your phone number and click Sign in.";
        if (current == null) return "create an order or a group order, or join a group order.";
        int me = customer.getCustomerId();
        switch (current.getStatus()) {
            case OPENED:
                if (current.getItemsOf(me).isEmpty()) return "click Add dishes. You can order from different stalls.";
                if (!paid) return "check your dishes, then click Pay my part. After the payment, you cannot change your dishes.";
                if (current.getOwnerCustomerId() != me) return "you paid. Wait for the owner to submit the order.";
                List<String> unpaid = current.getParticipants().stream().filter(c -> !current.hasPaid(c.getCustomerId()))
                        .map(Customer::getFullName).collect(Collectors.toList());
                return unpaid.isEmpty() ? "all participants paid. Click Submit order." : "wait for these participants to pay: " + String.join(", ", unpaid) + ".";
            case ORDERED:
            case BEING_COOKED:
                long left = Consts.PREPARATION_LIMIT_MINUTES - Duration.between(current.getSubmittedDate(), LocalDateTime.now()).toMinutes();
                return "the order is in preparation. Follow each dish below. Dishes that are not ready in "
                        + Math.max(left, 0) + " minute(s) are canceled and fully refunded.";
            case READY_TO_BE_SERVED:
                return "all dishes are ready. A waiter is on the way to serve them.";
            case SERVED:
                return "the order was served and is closed. Enjoy your meal!";
            default:
                return "all dishes were canceled and fully refunded.";
        }
    }

    /** {@return the selected dish} @throws IllegalArgumentException if no dish is selected */
    private OrderItem selectedItem() {
        int row = itemTable.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select one of your dishes in the table.");
        return shownItems.get(row);
    }

    /**
     * Gets the name of a participant, or "you" for the signed-in customer.
     *
     * @param order      the order
     * @param customerId ID of the participant
     * @return the name
     */
    private String nameOf(Order order, int customerId) {
        if (customer != null && customerId == customer.getCustomerId()) return "You";
        return order.getParticipants().stream().filter(c -> c.getCustomerId() == customerId).map(Customer::getFullName).findFirst().orElse("Customer " + customerId);
    }

    /**
     * Describes the progress of a submitted dish.
     *
     * @param item the dish
     * @return the text
     */
    static String itemText(OrderItem item) {
        return switch (item.getStatus()) {
            case WAITING -> "Waiting for the kitchen";
            case BEING_COOKED -> "Being cooked since " + FoodHubApp.TIME.format(item.getStartedDate());
            case READY -> "Ready";
            case SERVED -> "Served";
            case CANCELED -> "Canceled and refunded";
        };
    }

    /**
     * Describes an order status.
     *
     * @param status the status
     * @return the text
     */
    static String statusText(OrderStatus status) {
        return switch (status) {
            case OPENED -> "Open";
            case ORDERED -> "Ordered";
            case BEING_COOKED -> "Being cooked";
            case READY_TO_BE_SERVED -> "Ready to be served";
            case SERVED -> "Served";
            case CANCELED -> "Canceled";
        };
    }

    /**
     * Escapes text for an HTML label.
     *
     * @param text the text
     * @return the escaped text
     */
    private static String escape(String text) { return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;"); }
}
