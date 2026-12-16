package boundary;

import Entity.Customer;
import Entity.ItemStatus;
import Entity.Order;
import Entity.OrderItem;
import Entity.OrderStatus;
import control.OrderControl;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the "Serving" tab, used by the staff to follow the submitted orders.
 * <p>
 * The tab shows all submitted orders that are not closed, with their status and the progress of their dishes.
 * When all dishes of an order that are not canceled are ready, the system calls a waiter. When the waiter
 * arrives and serves the dishes, the staff member records it, and the order is closed.
 */
class ServingPanel extends JPanel implements FoodHubApp.LiveView {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for orders. */
    private final OrderControl control = OrderControl.getInstance();
    /** Employee ID field. */
    private final JTextField employee = new JTextField(8);
    /** The active orders. */
    private final DefaultTableModel orderModel = FoodHubApp.readOnlyModel("Order", "Type", "Owner", "Submitted", "Status", "Ready dishes", "Canceled dishes");
    /** Table of the active orders. */
    private final JTable orderTable = FoodHubApp.table(orderModel, "Active orders");
    /** The dishes of the selected order. */
    private final DefaultTableModel itemModel = FoodHubApp.readOnlyModel("Dish", "Stall", "Quantity", "Status");
    /** The orders in the rows of {@link #orderTable}. */
    private final ArrayList<Order> shown = new ArrayList<>();
    /** Records that the waiter served the selected order. */
    private final JButton serve = new JButton("Waiter arrived: serve order");
    /** Reloads the active orders. Enabled after the staff member loads the orders. */
    private final JButton refresh = new JButton("Refresh");
    /** ID of the loaded staff member, or 0 before the orders are loaded. */
    private int employeeId;

    /**
     * Creates the tab. The active orders show after the staff member enters a valid employee ID.
     *
     * @param app the main window
     */
    ServingPanel(FoodHubApp app) {
        super(new BorderLayout(12, 12));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(top, "Staff employee ID", employee);
        JButton load = new JButton("Load orders");
        top.add(load);
        top.add(new JLabel("Orders that are ready to be served are waiting for a waiter."));
        add(top, BorderLayout.NORTH);
        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(orderTable),
                new JScrollPane(FoodHubApp.table(itemModel, "Dishes of the selected order")));
        split.setResizeWeight(0.6);
        add(split, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        actions.add(refresh); actions.add(serve);
        add(actions, BorderLayout.SOUTH);
        orderTable.getSelectionModel().addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showItems(); });
        load.addActionListener(e -> app.perform(this::loadOrders));
        employee.addActionListener(e -> app.perform(this::loadOrders));
        refresh.addActionListener(e -> app.runTask("Loading the active orders...", () -> control.getActiveOrders(employeeId), this::show));
        serve.addActionListener(e -> app.perform(() -> {
            int id = employeeId;
            Order order = selected();
            app.runTask("Closing the order...", () -> { control.serveOrder(order.getOrderId(), id); return control.getActiveOrders(id); }, list -> {
                show(list);
                app.setStatus("Order " + order.getOrderId() + " was served and closed.");
            });
        }));
        refresh.setEnabled(false);
        showItems();
    }

    /** Checks the employee ID and loads the active orders. */
    private void loadOrders() {
        int id = FoodHubApp.number(employee, "employee ID");
        app.runTask("Loading the active orders...", () -> control.getActiveOrders(id), list -> {
            employeeId = id;
            refresh.setEnabled(true);
            show(list);
        });
    }

    /** {@inheritDoc} Reloads the active orders in the background and keeps the selected order. */
    @Override
    public void refreshQuietly() {
        int id = employeeId;
        if (id != 0) app.runQuietly(() -> control.getActiveOrders(id), this::show);
    }

    /**
     * Shows the active orders.
     *
     * @param orders the orders
     */
    private void show(List<Order> orders) {
        int selectedId = orderTable.getSelectedRow() >= 0 ? shown.get(orderTable.getSelectedRow()).getOrderId() : 0;
        orderModel.setRowCount(0);
        shown.clear();
        for (Order order : orders) {
            shown.add(order);
            long live = order.getItems().stream().filter(i -> i.getStatus() != ItemStatus.CANCELED).count();
            long ready = order.getItems().stream().filter(i -> i.getStatus() == ItemStatus.READY).count();
            long canceled = order.getItems().size() - live;
            String owner = order.getParticipants().stream().filter(c -> c.getCustomerId() == order.getOwnerCustomerId())
                    .map(Customer::getFullName).findFirst().orElse("-");
            orderModel.addRow(new Object[] {order.getOrderId(), order.isGroupOrder() ? "Group (" + order.getParticipants().size() + ")" : "Individual",
                    owner, FoodHubApp.format(order.getSubmittedDate()), OrderPanel.statusText(order.getStatus()), ready + " of " + live, canceled});
            if (order.getOrderId() == selectedId) orderTable.setRowSelectionInterval(shown.size() - 1, shown.size() - 1);
        }
        showItems();
    }

    /** Shows the dishes of the selected order and enables the serve action if the order is ready. */
    private void showItems() {
        itemModel.setRowCount(0);
        int row = orderTable.getSelectedRow();
        Order order = row >= 0 ? shown.get(row) : null;
        if (order != null) {
            for (OrderItem item : order.getItems()) {
                itemModel.addRow(new Object[] {item.getDishName(), item.getStallNumber(), item.getQuantity(), OrderPanel.itemText(item)});
            }
        }
        serve.setEnabled(order != null && order.getStatus() == OrderStatus.READY_TO_BE_SERVED);
    }

    /** {@return the selected order} @throws IllegalArgumentException if no order is selected */
    private Order selected() {
        int row = orderTable.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select an order.");
        return shown.get(row);
    }
}
