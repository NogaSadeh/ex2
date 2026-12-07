package boundary;

import Entity.Dish;
import Entity.Stall;
import control.DishControl;
import control.IVisionService;
import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import javax.swing.*;

/**
 * Boundary: the "Dishes" tab, used by stall representatives.
 * <p>
 * The representative enters an employee ID and loads the stalls that this employee represents.
 * The tab shows the dishes of the selected stall. The representative can create, save and
 * delete dishes. A {@link DishEditor} shows the selected dish. Before the user moves away
 * from a changed dish, the tab asks whether to discard the changes.
 */
class DishPanel extends JPanel {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for stalls and dishes. */
    private final DishControl control = DishControl.getInstance();
    /** Input field for the representative employee ID. */
    private final JTextField employee = new JTextField(8);
    /** Stalls of the loaded representative. */
    private final JComboBox<Stall> stalls = new JComboBox<>();
    /** Dishes of the selected stall. */
    private final DefaultListModel<Dish> model = new DefaultListModel<>();
    /** List of dishes of the selected stall. */
    private final JList<Dish> list = new JList<>(model);
    /** Editor for the selected dish. */
    private final DishEditor editor;
    /** ID of the loaded representative. */
    private int employeeId;
    /** The selected stall. */
    private Stall currentStall;
    /** The selected dish. */
    private Dish currentDish;
    /** {@code true} while the code changes the selection, so that the listeners ignore these changes. */
    private boolean loading;

    /**
     * Creates the tab.
     *
     * @param app    the main window
     * @param vision the vision service, or {@code null} if it is not available
     */
    DishPanel(FoodHubApp app, IVisionService vision) {
        super(new BorderLayout(12, 12));
        this.app = app;
        editor = new DishEditor(app, vision);
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel selector = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(selector, "Representative employee ID", employee);
        JButton load = new JButton("Load assigned stalls");
        selector.add(load);
        FoodHubApp.label(selector, "Stall", stalls);
        add(selector, BorderLayout.NORTH);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.getAccessibleContext().setAccessibleName("Dishes at the selected stall");
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(list), editor);
        split.setResizeWeight(0.28);
        split.setDividerLocation(280);
        add(split, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        JButton create = new JButton("New dish");
        JButton save = new JButton("Save dish");
        JButton delete = new JButton("Delete dish");
        actions.add(create); actions.add(delete); actions.add(save);
        add(actions, BorderLayout.SOUTH);
        load.addActionListener(e -> app.perform(() -> {
            int selectedEmployee = Integer.parseInt(employee.getText().trim());
            if (!discardChanges()) return;
            app.runTask("Loading assigned stalls...", () -> control.getStallsForRepresentative(selectedEmployee), found -> {
                employeeId = selectedEmployee;
                loading = true;
                stalls.removeAllItems();
                for (Stall stall : found) stalls.addItem(stall);
                loading = false;
                currentStall = (Stall) stalls.getSelectedItem();
                refresh();
                if (found.isEmpty()) JOptionPane.showMessageDialog(app, "No stalls are assigned to this employee.");
            });
        }));
        stalls.addActionListener(e -> {
            if (loading) return;
            if (!discardChanges()) {
                loading = true; stalls.setSelectedItem(currentStall); loading = false; return;
            }
            currentStall = (Stall) stalls.getSelectedItem();
            refresh();
        });
        list.addListSelectionListener(e -> {
            if (loading || e.getValueIsAdjusting()) return;
            if (!discardChanges()) {
                loading = true; list.setSelectedValue(currentDish, true); loading = false; return;
            }
            currentDish = list.getSelectedValue();
            editor.display(currentDish);
        });
        create.addActionListener(e -> app.perform(() -> {
            if (currentStall == null) throw new IllegalArgumentException("Load a representative's assigned stalls first.");
            if (!discardChanges()) return;
            app.runTask("Loading ingredients...", control::getAllIngredients, ingredients -> {
                editor.setAvailableIngredients(ingredients);
                loading = true; list.clearSelection(); loading = false;
                currentDish = null;
                editor.display(new Dish(0, currentStall.getStallNumber(), "", "", "", 0));
            });
        }));
        save.addActionListener(e -> app.perform(() -> {
            Dish dish = editor.value();
            app.runTask("Saving dish...", () -> dish.getDishId() == 0 ? control.addDish(dish, employeeId) : control.updateDish(dish, employeeId), saved -> refresh());
        }));
        delete.addActionListener(e -> app.perform(() -> {
            Dish dish = editor.value();
            if (dish.getDishId() == 0) throw new IllegalArgumentException("Select a saved dish to delete.");
            if (JOptionPane.showConfirmDialog(app, "Delete " + dish.getName() + "?", "Delete dish", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
            app.runTask("Deleting dish...", () -> control.deleteDish(dish.getDishId(), dish.getStallNumber(), employeeId), deleted -> {
                if (!deleted) JOptionPane.showMessageDialog(app, "The dish no longer exists. The list will reload.");
                refresh();
            });
        }));
    }

    /**
     * Asks the user whether to discard unsaved dish changes.
     *
     * @return {@code true} if there are no unsaved changes or the user agrees to discard them
     */
    boolean discardChanges() {
        return !editor.isDirty() || JOptionPane.showConfirmDialog(app, "Discard unsaved dish changes?", "Unsaved changes",
                JOptionPane.OK_CANCEL_OPTION) == JOptionPane.OK_OPTION;
    }

    /** Loads the dishes of the selected stall and the ingredient catalog, and selects the first dish. */
    private void refresh() {
        loading = true;
        model.clear(); currentDish = null; editor.display(null);
        loading = false;
        if (currentStall == null) {
            return;
        }
        int stallNumber = currentStall.getStallNumber();
        app.runTask("Loading dishes and ingredients...", () -> new StallData(control.getDishesByStall(stallNumber), control.getAllIngredients()), data -> {
            loading = true;
            model.clear();
            for (Dish dish : data.dishes) model.addElement(dish);
            editor.setAvailableIngredients(data.ingredients);
            currentDish = model.isEmpty() ? null : model.firstElement();
            list.setSelectedValue(currentDish, true);
            editor.display(currentDish);
            loading = false;
        });
    }

    /**
     * Result of the background load in {@link #refresh()}.
     *
     * @param dishes      the dishes of the stall
     * @param ingredients all ingredients in the catalog
     */
    private record StallData(ArrayList<Dish> dishes, ArrayList<Entity.Ingredient> ingredients) {}
}
