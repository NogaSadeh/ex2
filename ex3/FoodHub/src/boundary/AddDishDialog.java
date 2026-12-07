package boundary;

import Entity.Allergen;
import Entity.Dish;
import Entity.Ingredient;
import Entity.Stall;
import control.Consts;
import control.DishControl;
import control.OrderControl;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.stream.Collectors;
import javax.swing.*;

/**
 * Boundary: the dialog in which a customer selects a dish and its quantity, and adds it to an order.
 * <p>
 * The customer selects a stall and a dish. The dialog shows the dish details and the allergen
 * warnings of the dish ingredients. The dialog stays open, so the customer can add more dishes,
 * also from other stalls.
 */
class AddDishDialog extends JDialog {
    /** The main window. */
    private final FoodHubApp app;
    /** All stalls of the market. */
    private final JComboBox<Stall> stalls = new JComboBox<>();
    /** Dishes of the selected stall. */
    private final DefaultListModel<Dish> dishes = new DefaultListModel<>();
    /** List of the dishes of the selected stall. */
    private final JList<Dish> dishList = new JList<>(dishes);
    /** Details of the selected dish. */
    private final JTextArea details = new JTextArea(6, 34);
    /** Allergen warnings of the selected dish. */
    private final JTextArea allergens = new JTextArea(6, 34);
    /** Quantity to order. */
    private final JSpinner quantity = new JSpinner(new SpinnerNumberModel(1, 1, Consts.MAX_QUANTITY, 1));
    /** Confirmation of the last added dish. */
    private final JLabel added = new JLabel(" ");
    /** {@code true} if the customer added at least one dish. */
    private boolean changed;

    /**
     * Creates the dialog and loads the stalls.
     *
     * @param app        the main window
     * @param orderId    ID of the order
     * @param customerId ID of the customer who orders
     */
    AddDishDialog(FoodHubApp app, int orderId, int customerId) {
        super(app, "Add dishes to order " + orderId, true);
        this.app = app;
        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(top, "Stall", stalls);
        content.add(top, BorderLayout.NORTH);
        dishList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        dishList.getAccessibleContext().setAccessibleName("Dishes of the selected stall");
        JScrollPane dishScroll = new JScrollPane(dishList);
        dishScroll.setPreferredSize(new Dimension(260, 320));
        content.add(dishScroll, BorderLayout.WEST);
        details.setEditable(false); details.setLineWrap(true); details.setWrapStyleWord(true);
        details.getAccessibleContext().setAccessibleName("Dish details");
        allergens.setEditable(false); allergens.setLineWrap(true); allergens.setWrapStyleWord(true);
        allergens.setForeground(new Color(0xA00000));
        allergens.getAccessibleContext().setAccessibleName("Allergen warnings");
        JPanel info = new JPanel(new BorderLayout(6, 6));
        info.add(titled(details, "Dish details"), BorderLayout.NORTH);
        info.add(titled(allergens, "Allergen warnings"), BorderLayout.CENTER);
        content.add(info, BorderLayout.CENTER);
        JPanel bottom = new JPanel(new BorderLayout());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        FoodHubApp.label(actions, "Quantity", quantity);
        JButton add = new JButton("Add to order");
        JButton close = new JButton("Close");
        actions.add(add); actions.add(close);
        bottom.add(added, BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST);
        content.add(bottom, BorderLayout.SOUTH);
        setContentPane(content);
        getRootPane().setDefaultButton(add);
        showDish(null);

        stalls.addActionListener(e -> loadDishes());
        dishList.addListSelectionListener(e -> { if (!e.getValueIsAdjusting()) showDish(dishList.getSelectedValue()); });
        add.addActionListener(e -> app.perform(() -> {
            Dish dish = dishList.getSelectedValue();
            if (dish == null) throw new IllegalArgumentException("Select a dish.");
            int count = (Integer) quantity.getValue();
            app.runTask("Adding the dish to the order...", () -> { OrderControl.getInstance().addItem(orderId, customerId, dish.getDishId(), count); return true; }, ok -> {
                changed = true;
                added.setText("Added " + count + " × " + dish.getName() + ".");
                quantity.setValue(1);
            });
        }));
        close.addActionListener(e -> dispose());
        app.runTask("Loading the stalls...", DishControl.getInstance()::getAllStalls, list -> {
            for (Stall stall : list) stalls.addItem(stall);
        });
        pack();
        setLocationRelativeTo(app);
    }

    /** {@return {@code true} if the customer added at least one dish} */
    boolean isChanged() { return changed; }

    /** Loads the dishes of the selected stall. */
    private void loadDishes() {
        Stall stall = (Stall) stalls.getSelectedItem();
        dishes.clear();
        showDish(null);
        if (stall == null) return;
        app.runTask("Loading the menu of " + stall.getName() + "...", () -> DishControl.getInstance().getDishesByStall(stall.getStallNumber()), list -> {
            for (Dish dish : list) dishes.addElement(dish);
            if (!dishes.isEmpty()) dishList.setSelectedIndex(0);
        });
    }

    /**
     * Shows the details and the allergen warnings of a dish.
     *
     * @param dish the dish, or {@code null}
     */
    private void showDish(Dish dish) {
        if (dish == null) {
            details.setText("Select a stall and a dish.");
            allergens.setText("");
            return;
        }
        details.setText(dish.getName() + "\nFood type: " + dish.getFoodType() + "\nPrice: " + String.format("%.2f", dish.getPrice())
                + "\nIngredients: " + dish.getIngredients().stream().map(Ingredient::getIngredientName).collect(Collectors.joining(", ")));
        details.setCaretPosition(0);
        allergens.setText("Checking allergens...");
        ArrayList<Ingredient> ingredients = dish.getIngredients();
        app.runTask("Checking allergens...", () -> DishControl.getInstance().getAllergenWarnings(ingredients), warnings -> {
            if (dishList.getSelectedValue() != dish) return;
            if (warnings.isEmpty()) { allergens.setText("No allergens are declared for the ingredients of this dish."); return; }
            StringBuilder text = new StringBuilder("WARNING: this dish contains allergens.\n");
            for (Allergen allergen : warnings) {
                text.append("\n• ").append(allergen.getName()).append(" (from ")
                    .append(allergen.getTriggeringIngredients().stream().map(Ingredient::getIngredientName).collect(Collectors.joining(", ")))
                    .append("): ").append(allergen.getDescription());
            }
            allergens.setText(text.toString());
            allergens.setCaretPosition(0);
        });
    }

    /**
     * Puts a text area in a scroll pane with a titled border.
     *
     * @param area  the text area
     * @param title the title
     * @return the scroll pane
     */
    private static JScrollPane titled(JTextArea area, String title) {
        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createTitledBorder(title));
        return scroll;
    }
}
