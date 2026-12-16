package boundary;

import Entity.ItemStatus;
import Entity.Order;
import Entity.OrderItem;
import Entity.Stall;
import control.Consts;
import control.KitchenControl;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the "Kitchen" tab, used by the staff of a stall.
 * <p>
 * The staff member enters an employee ID and selects a stall. The tab shows the dishes that the stall
 * must prepare, with the time that is left before the {@value Consts#PREPARATION_LIMIT_MINUTES}-minute limit.
 * The staff member reports when each dish starts and when it is ready, and can pause and resume the kitchen.
 */
class KitchenPanel extends JPanel implements FoodHubApp.LiveView {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for the kitchens. */
    private final KitchenControl control = KitchenControl.getInstance();
    /** Employee ID field. */
    private final JTextField employee = new JTextField(8);
    /** Stalls of the staff member. */
    private final JComboBox<Stall> stalls = new JComboBox<>();
    /** Kitchen state of the selected stall. */
    private final JLabel kitchen = new JLabel(" ");
    /** Tells the staff member why the table is empty. */
    private final JLabel empty = new JLabel(" ");
    /** Pauses or resumes the kitchen. */
    private final JButton pause = new JButton("Pause kitchen");
    /** The dishes to prepare. */
    private final DefaultTableModel model = FoodHubApp.readOnlyModel("Order", "Submitted", "Time left", "Dish", "Quantity", "Status");
    /** Table of the dishes to prepare. */
    private final JTable table = FoodHubApp.table(model, "Dishes to prepare");
    /** The items in the rows of {@link #table}. */
    private final ArrayList<OrderItem> shown = new ArrayList<>();
    /** Action buttons. */
    private final JButton start = new JButton("Start cooking"), ready = new JButton("Mark ready"), refresh = new JButton("Refresh");
    /** ID of the loaded staff member. */
    private int employeeId;
    /** The selected stall, with its pause state. */
    private Stall stall;
    /** {@code true} while the code changes the stall list, so that the listener ignores these changes. */
    private boolean loading;

    /**
     * Creates the tab.
     *
     * @param app the main window
     */
    KitchenPanel(FoodHubApp app) {
        super(new BorderLayout(12, 12));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(top, "Staff employee ID", employee);
        JButton load = new JButton("Load my stalls");
        top.add(load);
        FoodHubApp.label(top, "Stall", stalls);
        top.add(Box.createHorizontalStrut(12));
        top.add(kitchen);
        top.add(pause);
        add(top, BorderLayout.NORTH);
        JPanel center = new JPanel(new BorderLayout(0, 6));
        center.add(empty, BorderLayout.NORTH);
        center.add(new JScrollPane(table), BorderLayout.CENTER);
        add(center, BorderLayout.CENTER);
        JPanel south = new JPanel(new BorderLayout());
        south.add(new JLabel("<html>Dishes that are not ready " + Consts.PREPARATION_LIMIT_MINUTES + " minutes after the submission are canceled and refunded. "
                + "A kitchen that is paused for more than " + Consts.PAUSE_LIMIT_MINUTES + " minutes cancels all its unready dishes.</html>"), BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        actions.add(refresh); actions.add(start); actions.add(ready);
        south.add(actions, BorderLayout.EAST);
        add(south, BorderLayout.SOUTH);

        load.addActionListener(e -> app.perform(this::loadStalls));
        employee.addActionListener(e -> app.perform(this::loadStalls));
        stalls.addActionListener(e -> {
            if (loading) return;
            stall = (Stall) stalls.getSelectedItem();
            reload();
        });
        table.getSelectionModel().addListSelectionListener(e -> updateButtons());
        start.addActionListener(e -> app.perform(() -> act("Starting the dish...", item -> control.startItem(item.getOrderItemId(), employeeId))));
        ready.addActionListener(e -> app.perform(() -> act("Marking the dish ready...", item -> control.finishItem(item.getOrderItemId(), employeeId))));
        pause.addActionListener(e -> app.perform(() -> {
            if (stall == null) throw new IllegalArgumentException("Load your stalls first.");
            int number = stall.getStallNumber();
            boolean paused = stall.isPaused();
            if (!paused && JOptionPane.showConfirmDialog(app, "Pause the kitchen of " + stall.getName() + "? If it stays paused for more than "
                    + Consts.PAUSE_LIMIT_MINUTES + " minutes, all its unready dishes are canceled and refunded.", "Pause kitchen", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            app.runTask(paused ? "Resuming the kitchen..." : "Pausing the kitchen...", () -> {
                if (paused) control.resumeStall(number, employeeId); else control.pauseStall(number, employeeId);
                return true;
            }, ok -> reload());
        }));
        refresh.addActionListener(e -> reload());
        updateButtons();
    }

    /** Loads the stalls of the staff member, and selects the first stall that has dishes in its queue. */
    private void loadStalls() {
        int id = FoodHubApp.number(employee, "employee ID");
        app.runTask("Loading your stalls...", () -> new Stalls(control.getStallsForStaff(id), control.getStallsWithDishes()), result -> {
            List<Stall> list = result.stalls();
            employeeId = id;
            loading = true;
            stalls.removeAllItems();
            for (Stall s : list) stalls.addItem(s);
            list.stream().filter(s -> result.withDishes().contains(s.getStallNumber())).findFirst().ifPresent(stalls::setSelectedItem);
            loading = false;
            stall = (Stall) stalls.getSelectedItem();
            reload();
            if (list.isEmpty()) JOptionPane.showMessageDialog(app, "No stalls are assigned to this employee.");
        });
    }

    /**
     * Runs an action on the selected dish, then reloads the queue.
     *
     * @param message status line text
     * @param action  the action
     */
    private void act(String message, java.util.function.Consumer<OrderItem> action) {
        int row = table.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select a dish in the table.");
        OrderItem item = shown.get(row);
        app.runTask(message, () -> { action.accept(item); return true; }, ok -> reload());
    }

    /** Reloads the stall state and the dish queue. */
    private void reload() {
        if (stall == null) { show(null, List.of()); return; }
        int number = stall.getStallNumber();
        app.runTask("Loading the kitchen queue...", () -> new Queue(control.getStall(number), control.getKitchenQueue(number, employeeId)),
                queue -> show(queue.stall, queue.orders));
    }

    /** {@inheritDoc} Reloads the stall state and the queue in the background, and keeps the selected dish. */
    @Override
    public void refreshQuietly() {
        if (stall == null) return;
        int number = stall.getStallNumber();
        int id = employeeId;
        app.runQuietly(() -> new Queue(control.getStall(number), control.getKitchenQueue(number, id)), queue -> {
            if (stall != null && stall.getStallNumber() == number) show(queue.stall, queue.orders);
        });
    }

    /**
     * Shows the stall state and the dishes to prepare.
     *
     * @param current the stall, or {@code null}
     * @param orders  the active orders with the dishes of the stall
     */
    private void show(Stall current, List<Order> orders) {
        int selected = table.getSelectedRow() >= 0 ? shown.get(table.getSelectedRow()).getOrderItemId() : 0;
        if (current != null) stall = current;
        model.setRowCount(0);
        shown.clear();
        LocalDateTime now = LocalDateTime.now();
        for (Order order : orders) {
            for (OrderItem item : order.getItems()) {
                shown.add(item);
                long seconds = Consts.PREPARATION_LIMIT_MINUTES * 60L - Duration.between(order.getSubmittedDate(), now).toSeconds();
                String left = item.getStatus().isNotReady() ? (seconds <= 0 ? "Time is up" : String.format("%d:%02d", seconds / 60, seconds % 60)) : "-";
                String status = item.getStatus().isNotReady() && stall.isPaused() ? OrderPanel.itemText(item) + " (paused)" : OrderPanel.itemText(item);
                model.addRow(new Object[] {order.getOrderId(), FoodHubApp.format(order.getSubmittedDate()), left, item.getDishName(), item.getQuantity(), status});
                if (item.getOrderItemId() == selected) table.setRowSelectionInterval(shown.size() - 1, shown.size() - 1);
            }
        }
        empty.setText(stall != null && shown.isEmpty()
                ? "No dishes to prepare at this stall. Dishes show here after a customer submits an order." : " ");
        if (current == null) kitchen.setText(" ");
        else if (current.isPaused()) kitchen.setText("<html>Kitchen: <b style='color:#A00000'>PAUSED</b> since " + FoodHubApp.format(current.getPausedSince()) + "</html>");
        else kitchen.setText("<html>Kitchen: <b style='color:#006000'>working</b></html>");
        pause.setText(current != null && current.isPaused() ? "Resume kitchen" : "Pause kitchen");
        updateButtons();
    }

    /** Enables the actions that are possible for the selected dish. */
    private void updateButtons() {
        int row = table.getSelectedRow();
        ItemStatus status = row >= 0 ? shown.get(row).getStatus() : null;
        boolean working = stall != null && !stall.isPaused();
        start.setEnabled(working && status == ItemStatus.WAITING);
        ready.setEnabled(working && status == ItemStatus.BEING_COOKED);
        pause.setEnabled(stall != null);
        refresh.setEnabled(stall != null);
    }

    /**
     * Result of a background load of the kitchen.
     *
     * @param stall  the stall with its pause state
     * @param orders the active orders with the dishes of the stall
     */
    private record Queue(Stall stall, List<Order> orders) {}

    /**
     * Result of a background load of the stalls.
     *
     * @param stalls     the stalls of the staff member
     * @param withDishes the numbers of the stalls that have dishes in their queue
     */
    private record Stalls(List<Stall> stalls, List<Integer> withDishes) {}
}
