import boundary.FoodHubApp;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.ArrayList;
import javax.imageio.ImageIO;
import javax.swing.*;

/**
 * UI test of the order tabs: a customer orders and pays, the kitchen prepares the dish, the waiter serves it,
 * and the manager shows the report. Usage: java OrderUiTest path/to/FoodHub.accdb screenshot-folder.
 * The test works on a copy of the database and saves a screenshot of each tab.
 */
public class OrderUiTest {
    private static FoodHubApp app;
    private static int checks;
    private static Path shots;

    public static void main(String[] args) throws Exception {
        Path database = Files.createTempDirectory("foodhub-order-ui-").resolve("FoodHub.accdb");
        Files.copy(Path.of(args[0]), database);
        System.setProperty("foodhub.db.path", database.toString());
        shots = Files.createDirectories(Path.of(args[1]));
        try {
            SwingUtilities.invokeAndWait(() -> {
                try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
                catch (Exception e) { throw new RuntimeException(e); }
                app = new FoodHubApp(null); app.setSize(1200, 820); app.setVisible(true);
            });
            idle();
            edt(() -> {
                tabs().setSelectedIndex(tabs().indexOfTab("Kitchen"));
                field("Staff employee ID").setText("10001");
                field("Staff employee ID").postActionEvent();
            });
            idle();
            edt(() -> {
                check(table("Dishes to prepare").getRowCount() > 0 && !labelContains("No dishes to prepare"), "Load the stalls with Enter; select the first stall with dishes");
                all(openTab(), JComboBox.class).get(0).setSelectedIndex(0);
            });
            idle();
            edt(() -> {
                check(table("Dishes to prepare").getRowCount() == 0 && labelContains("No dishes to prepare"), "Tell the staff member why the queue is empty");
                tabs().setSelectedIndex(tabs().indexOfTab("Serving"));
                check(table("Active orders").getRowCount() == 0 && !button("Refresh").isEnabled(), "Show no orders before the employee ID");
                field("Staff employee ID").setText("999999");
            });
            respondToDialog("OK");
            edt(() -> field("Staff employee ID").postActionEvent());
            idle();
            waitNoDialog();
            edt(() -> {
                check(table("Active orders").getRowCount() == 0, "Reject an employee ID that is not staff");
                field("Staff employee ID").setText("10001");
                field("Staff employee ID").postActionEvent();
            });
            idle();
            edt(() -> {
                check(table("Active orders").getRowCount() > 0 && button("Refresh").isEnabled(), "Load the active orders with Enter");
                tabs().setSelectedIndex(0);
            });
            idle();
            edt(() -> {
                check(tabs().getTitleAt(0).equals("Customer orders"), "Open the customer tab first");
                check(!button("New order").isEnabled() && !button("Pay my part").isEnabled(), "Disable order actions before sign-in");
                field("Phone number").setText("050-000-0001");
                button("Sign in").doClick();
            });
            idle();
            edt(() -> {
                check(labelContains("Signed in: Dana Rosen"), "Sign in with a phone number");
                button("New order").doClick();
            });
            idle();
            edt(() -> check(button("Add dishes...").isEnabled() && !button("Pay my part").isEnabled(), "Open a new order; nothing to pay yet"));
            SwingUtilities.invokeLater(() -> button("Add dishes...").doClick());
            JDialog dialog = waitForDialog("Add dishes");
            idle();
            edt(() -> {
                check(find(dialog, JList.class, "Dishes of the selected stall").getModel().getSize() > 0, "Show the menu of the first stall");
                check(!find(dialog, JTextArea.class, "Allergen warnings").getText().isBlank(), "Show the allergen warnings of the dish");
                button(dialog, "Add to order").doClick();
            });
            idle();
            edt(() -> {
                check(all(dialog, JLabel.class).stream().anyMatch(l -> l.getText().startsWith("Added 1 ×")), "Confirm the added dish");
                shot(dialog, "add-dish-dialog.png");
                button(dialog, "Close").doClick();
            });
            idle();
            edt(() -> {
                check(table("Ordered dishes").getRowCount() == 1 && button("Pay my part").isEnabled(), "Show the dish in the order");
                shot(app, "customer-tab.png");
            });
            respondToDialog("OK");
            edt(() -> button("Pay my part").doClick());
            respondToDialog("OK");
            idle();
            waitNoDialog();
            edt(() -> check(!button("Add dishes...").isEnabled() && button("Submit order").isEnabled(), "Lock dishes after payment; allow submission"));
            respondToDialog("OK");
            edt(() -> button("Submit order").doClick());
            respondToDialog("OK");
            idle();
            waitNoDialog();
            edt(() -> {
                check(labelContains("in preparation"), "Tell the owner that the order is in preparation");
                tabs().setSelectedIndex(tabs().indexOfTab("Kitchen"));
                field("Staff employee ID").setText("10001");
                button("Load my stalls").doClick();
            });
            idle();
            edt(() -> {
                JTable queue = table("Dishes to prepare");
                check(queue.getRowCount() > 0, "Show the kitchen queue of the stall");
                queue.setRowSelectionInterval(queue.getRowCount() - 1, queue.getRowCount() - 1);
                button("Start cooking").doClick();
            });
            idle();
            edt(() -> {
                JTable queue = table("Dishes to prepare");
                queue.setRowSelectionInterval(queue.getRowCount() - 1, queue.getRowCount() - 1);
                check(queue.getValueAt(queue.getRowCount() - 1, 5).toString().startsWith("Being cooked"), "Start a dish");
                button("Mark ready").doClick();
            });
            idle();
            edt(() -> {
                shot(app, "kitchen-tab.png");
                tabs().setSelectedIndex(tabs().indexOfTab("Serving"));
                field("Staff employee ID").setText("10001");
                button("Load orders").doClick();
            });
            idle();
            int[] before = new int[1];
            edt(() -> {
                JTable orders = table("Active orders");
                before[0] = orders.getRowCount();
                int row = -1;
                for (int i = 0; i < orders.getRowCount(); i++) if (orders.getValueAt(i, 4).equals("Ready to be served")) row = i;
                check(row >= 0, "Show the ready order for the waiter");
                orders.setRowSelectionInterval(row, row);
                shot(app, "serving-tab.png");
                button("Waiter arrived: serve order").doClick();
            });
            idle();
            edt(() -> {
                check(table("Active orders").getRowCount() == before[0] - 1, "Close the served order");
                tabs().setSelectedIndex(tabs().indexOfTab("Reports"));
                field("Market manager employee ID").setText("10001");
                button("Show Yearly Revenue Report").doClick();
            });
            idle();
            edt(() -> {
                check(table("Yearly Revenue Report").getRowCount() > 400, "Show the yearly revenue of each stall");
                shot(app, "reports-tab.png");
                tabs().setSelectedIndex(0);
            });
            idle();
            edt(() -> shot(app, "customer-tab-served.png"));
            System.out.println("Passed " + checks + " order UI checks. Screenshots: " + shots);
        } finally {
            if (app != null) edt(() -> app.dispose());
        }
    }

    private static JTabbedPane tabs() { return all(app, JTabbedPane.class).get(0); }

    /** Components of the open tab only, so that fields with the same label in other tabs are not found. */
    private static Container openTab() { return (Container) tabs().getSelectedComponent(); }

    private static void edt(Runnable action) throws Exception { SwingUtilities.invokeAndWait(action); }

    private static void shot(Component component, String name) {
        BufferedImage image = new BufferedImage(component.getWidth(), component.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = image.createGraphics(); component.paintAll(graphics); graphics.dispose();
        try { ImageIO.write(image, "png", shots.resolve(name).toFile()); } catch (java.io.IOException e) { throw new RuntimeException(e); }
    }

    private static void respondToDialog(String choice) {
        Timer timer = new Timer(100, null);
        timer.addActionListener(e -> {
            for (Window window : Window.getWindows()) {
                if (!(window instanceof JDialog) || !window.isVisible() || ((JDialog) window).getTitle().startsWith("Add dishes")) continue;
                for (JButton button : all(window, JButton.class)) {
                    if (choice.equals(button.getText())) { timer.stop(); button.doClick(); return; }
                }
            }
        });
        timer.start();
    }

    private static JDialog waitForDialog(String titleStart) throws Exception {
        for (int i = 0; i < 300; i++) {
            for (Window window : Window.getWindows()) {
                if (window instanceof JDialog d && d.isVisible() && d.getTitle().startsWith(titleStart)) return d;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Dialog did not open: " + titleStart);
    }

    private static void waitNoDialog() throws Exception {
        for (int i = 0; i < 300; i++) {
            boolean open = false;
            for (Window window : Window.getWindows()) open |= window instanceof JDialog && window.isVisible();
            if (!open) return;
            Thread.sleep(50);
        }
        throw new AssertionError("A dialog stayed open");
    }

    private static void idle() throws Exception {
        long deadline = System.nanoTime() + 60_000_000_000L;
        while (System.nanoTime() < deadline) {
            Thread.sleep(150);
            boolean[] enabled = {false}; edt(() -> enabled[0] = app.isEnabled());
            if (enabled[0]) return;
        }
        throw new AssertionError("Background task did not complete");
    }

    private static JButton button(String text) { return button(openTab(), text); }

    private static JButton button(Container root, String text) {
        return all(root, JButton.class).stream().filter(b -> text.equals(b.getText())).findFirst().orElseThrow(() -> new AssertionError("No button " + text));
    }

    private static JTextField field(String text) {
        return all(openTab(), JLabel.class).stream().filter(l -> text.equals(l.getText())).map(l -> (JTextField) l.getLabelFor()).findFirst().orElseThrow();
    }

    private static boolean labelContains(String text) { return all(openTab(), JLabel.class).stream().anyMatch(l -> l.getText() != null && l.getText().contains(text)); }

    private static JTable table(String name) { return find(openTab(), JTable.class, name); }

    private static <T extends JComponent> T find(Container root, Class<T> type, String accessibleName) {
        return all(root, type).stream().filter(c -> accessibleName.equals(c.getAccessibleContext().getAccessibleName())).findFirst()
                .orElseThrow(() -> new AssertionError("No component " + accessibleName));
    }

    private static <T extends Component> ArrayList<T> all(Container root, Class<T> type) {
        ArrayList<T> result = new ArrayList<>();
        Component[] children = root instanceof JDialog d ? d.getContentPane().getComponents() : root.getComponents();
        for (Component child : children) {
            if (type.isInstance(child)) result.add(type.cast(child));
            if (child instanceof Container) result.addAll(all((Container) child, type));
        }
        return result;
    }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
        checks++;
    }
}
