package boundary;

import Entity.Ingredient;
import control.DishControl;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the "Ingredients" tab.
 * <p>
 * It shows the ingredient catalog. The user can add, rename and delete ingredients.
 * An ingredient that a dish or an allergen uses cannot be deleted.
 */
class IngredientPanel extends JPanel {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for ingredients. */
    private final DishControl control = DishControl.getInstance();
    /** Read-only table model: ID and ingredient name. */
    private final DefaultTableModel model = new DefaultTableModel(new Object[]{"ID", "Ingredient name"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) { return false; }
    };
    /** Table of ingredients. */
    private final JTable table = new JTable(model);

    /**
     * Creates the tab with its table and its buttons, and starts to load the ingredients.
     *
     * @param app the main window
     */
    IngredientPanel(FoodHubApp app) {
        super(new BorderLayout(12, 12));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(new JLabel("Manage the ingredient catalog. Linked ingredients cannot be deleted."), BorderLayout.NORTH);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getAccessibleContext().setAccessibleName("Ingredient catalog");
        add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        JButton refresh = new JButton("Refresh ingredients");
        JButton create = new JButton("New ingredient");
        JButton edit = new JButton("Rename ingredient");
        JButton delete = new JButton("Delete ingredient");
        actions.add(refresh); actions.add(create); actions.add(edit); actions.add(delete);
        add(actions, BorderLayout.SOUTH);
        refresh.addActionListener(e -> refresh());
        create.addActionListener(e -> edit(new Ingredient(0, "")));
        edit.addActionListener(e -> app.perform(() -> edit(selectedIngredient())));
        delete.addActionListener(e -> app.perform(() -> {
            Ingredient ingredient = selectedIngredient();
            if (JOptionPane.showConfirmDialog(app, "Delete " + ingredient.getIngredientName() + "?", "Delete ingredient", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            app.runTask("Deleting ingredient...", () -> control.deleteIngredient(ingredient.getIngredientId()), deleted -> refresh());
        }));
        refresh();
    }

    /**
     * Gets the ingredient in the selected table row.
     *
     * @return the selected ingredient
     * @throws IllegalArgumentException if no row is selected
     */
    private Ingredient selectedIngredient() {
        int row = table.getSelectedRow();
        if (row < 0) throw new IllegalArgumentException("Select an ingredient first.");
        row = table.convertRowIndexToModel(row);
        return new Ingredient((Integer) model.getValueAt(row, 0), (String) model.getValueAt(row, 1));
    }

    /**
     * Asks the user for an ingredient name, then saves the ingredient.
     *
     * @param ingredient the ingredient to save; ID 0 means a new ingredient
     */
    private void edit(Ingredient ingredient) {
        String name = JOptionPane.showInputDialog(app, "Ingredient name", ingredient.getIngredientName());
        if (name == null) return;
        ingredient.setIngredientName(name);
        app.runTask("Saving ingredient...", () -> { control.saveIngredient(ingredient); return ingredient; }, saved -> refresh());
    }

    /** Loads the ingredients from the database and shows them in the table. */
    private void refresh() {
        app.runTask("Loading ingredients...", control::getAllIngredients, ingredients -> {
            model.setRowCount(0);
            for (Ingredient ingredient : ingredients) model.addRow(new Object[]{ingredient.getIngredientId(), ingredient.getIngredientName()});
        });
    }
}
