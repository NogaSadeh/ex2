package boundary;

import control.IVisionService;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.*;

/**
 * Boundary: the main window of the FoodHub Market application, and its entry point.
 * <p>
 * The window has three tabs: Dishes ({@link DishPanel}), Ingredients ({@link IngredientPanel})
 * and Allergen catalog ({@link AllergenPanel}). A status line at the bottom shows the current task.
 */
public class FoodHubApp extends JFrame {
    /** Status line at the bottom of the window. */
    private final JLabel status = new JLabel("Select a representative to manage dishes.");
    /** The Dishes tab. The window asks it about unsaved changes before it closes. */
    private final DishPanel dishes;

    /**
     * Creates the main window.
     *
     * @param visionService the vision service that detects ingredients from a dish image,
     *                      or {@code null} if automatic detection is not available
     */
    public FoodHubApp(IVisionService visionService) {
        super("FoodHub Market");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        dishes = new DishPanel(this, visionService);
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Dishes", dishes);
        tabs.addTab("Ingredients", new IngredientPanel(this));
        tabs.addTab("Allergen catalog", new AllergenPanel(this));
        add(tabs, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        add(status, BorderLayout.SOUTH);
        setMinimumSize(new Dimension(900, 650));
        setSize(1120, 800);
        setLocationRelativeTo(null);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent event) {
                if (dishes.discardChanges()) dispose();
            }
        });
    }

    /**
     * Runs a task in the background, so that the window does not freeze.
     * While the task runs, the window is disabled and the status line shows {@code message}.
     * When the task ends, {@code finished} runs on the Swing thread with the result.
     * If the task fails, the window shows the error.
     *
     * @param message  text for the status line
     * @param task     the work to run in the background, for example a database call
     * @param finished the action to run with the result
     * @param <T>      type of the result
     */
    <T> void runTask(String message, Callable<T> task, Consumer<T> finished) {
        setEnabled(false);
        status.setText(message);
        new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception { return task.call(); }

            @Override
            protected void done() {
                setEnabled(true);
                try {
                    T result = get();
                    status.setText("Ready.");
                    finished.accept(result);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    showError(e);
                } catch (ExecutionException e) {
                    showError(e.getCause());
                } catch (RuntimeException e) {
                    showError(e);
                }
            }
        }.execute();
    }

    /**
     * Runs a user action and shows an error dialog if the action rejects the input.
     *
     * @param action the action to run
     */
    void perform(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException e) { showError(e); }
    }

    /**
     * Shows an error message in a dialog and in the status line.
     *
     * @param error the error to show
     */
    void showError(Throwable error) {
        status.setText("Action failed. Check the error and try again.");
        JOptionPane.showMessageDialog(this, error.getMessage(), "FoodHub error", JOptionPane.ERROR_MESSAGE);
    }

    /**
     * Adds a field and its label to a form. The label is linked to the field for screen readers.
     *
     * @param form  the form panel
     * @param text  the label text
     * @param field the input field
     */
    static void label(JPanel form, String text, JComponent field) {
        JLabel label = new JLabel(text);
        label.setLabelFor(field);
        form.add(label);
        form.add(field);
    }

    /**
     * Starts the application. It uses the look and feel of the operating system and
     * opens the main window without a vision service.
     *
     * @param args command-line arguments (not used)
     */
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
            catch (ReflectiveOperationException | UnsupportedLookAndFeelException e) { System.err.println(e.getMessage()); }
            new FoodHubApp(null).setVisible(true);
        });
    }
}
