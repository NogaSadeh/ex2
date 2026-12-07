package boundary;

import control.IVisionService;
import control.KitchenControl;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the main window of the FoodHub Market application, and its entry point.
 * <p>
 * The window has these tabs: Customer orders ({@link OrderPanel}), Kitchen ({@link KitchenPanel}),
 * Serving ({@link ServingPanel}), Reports ({@link ReportPanel}), Dishes ({@link DishPanel}),
 * Ingredients ({@link IngredientPanel}) and Allergen catalog ({@link AllergenPanel}).
 * A status line at the bottom shows the current task.
 * <p>
 * All database work runs on one background thread, in the order of the requests. Every
 * {@value #REFRESH_SECONDS} seconds, the window applies the preparation time limits and refreshes the open tab.
 */
public class FoodHubApp extends JFrame {
    /** Status line at the bottom of the window. */
    private final JLabel status = new JLabel("Select a representative to manage dishes.");
    /** The Dishes tab. The window asks it about unsaved changes before it closes. */
    private final DishPanel dishes;
    /** Interval of the automatic time-limit check and tab refresh, in seconds. */
    static final int REFRESH_SECONDS = 30;
    /** Date and time format in the tables. */
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    /** The single background thread for database work. */
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "FoodHub database");
        thread.setDaemon(true);
        return thread;
    });
    /** The tabs. */
    private final JTabbedPane tabs = new JTabbedPane();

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
        tabs.addTab("Customer orders", new OrderPanel(this));
        tabs.addTab("Kitchen", new KitchenPanel(this));
        tabs.addTab("Serving", new ServingPanel(this));
        tabs.addTab("Reports", new ReportPanel(this));
        tabs.addTab("Dishes", dishes);
        tabs.addTab("Ingredients", new IngredientPanel(this));
        tabs.addTab("Allergen catalog", new AllergenPanel(this));
        add(tabs, BorderLayout.CENTER);
        status.setText("Enter your phone number to order, or an employee ID to work.");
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
        tabs.addChangeListener(e -> refreshOpenTab());
        new Timer(REFRESH_SECONDS * 1000, e -> checkTimeLimits()).start();
        checkTimeLimits();
    }

    /**
     * Applies the preparation time limits in the background, then refreshes the open tab.
     * If dishes were canceled, the status line tells the user.
     */
    private void checkTimeLimits() {
        runQuietly(() -> KitchenControl.getInstance().enforceTimeLimits(LocalDateTime.now()), canceled -> {
            if (canceled > 0) status.setText(canceled + " dish(es) passed the time limit. They were canceled and fully refunded.");
            refreshOpenTab();
        });
    }

    /** Refreshes the open tab, if it shows live data. */
    private void refreshOpenTab() {
        if (tabs.getSelectedComponent() instanceof LiveView view) view.refreshQuietly();
    }

    /** A tab that shows data that changes while the user looks at it. */
    interface LiveView {
        /** Reloads the data without blocking the window. The selection must stay the same. */
        void refreshQuietly();
    }

    /**
     * Runs a task in the background, so that the window does not freeze.
     * While the task runs, the window is disabled and the status line shows {@code message}.
     * When the task ends, {@code finished} runs on the Swing thread with the result.
     * If the task fails, the window shows the error.
     *
     * @param message  text for the status line
     * @param work     the work to run in the background, for example a database call
     * @param finished the action to run with the result
     * @param <T>      type of the result
     */
    <T> void runTask(String message, Callable<T> work, Consumer<T> finished) {
        setEnabled(false);
        status.setText(message);
        SwingWorker<T, Void> task = new SwingWorker<>() {
            @Override
            protected T doInBackground() throws Exception { return work.call(); }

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
        };
        worker.execute(task);
    }

    /**
     * Runs a task in the background without disabling the window, for automatic refreshes.
     * If the task fails, the status line shows the error.
     *
     * @param task     the work to run in the background
     * @param finished the action to run on the Swing thread with the result
     * @param <T>      type of the result
     */
    <T> void runQuietly(Callable<T> task, Consumer<T> finished) {
        worker.execute(new SwingWorker<T, Void>() {
            @Override
            protected T doInBackground() throws Exception { return task.call(); }

            @Override
            protected void done() {
                try {
                    finished.accept(get());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException | RuntimeException e) {
                    Throwable cause = e instanceof ExecutionException ? e.getCause() : e;
                    status.setText("Automatic refresh failed: " + cause.getMessage());
                }
            }
        });
    }

    /**
     * Shows a message in the status line.
     *
     * @param text the message
     */
    void setStatus(String text) { status.setText(text); }

    /**
     * Makes a table model whose cells the user cannot edit.
     *
     * @param columns the column names
     * @return the table model
     */
    static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    /**
     * Makes a table with single-row selection and an accessible name.
     *
     * @param model the table model
     * @param name  the accessible name
     * @return the table
     */
    static JTable table(DefaultTableModel model, String name) {
        JTable table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.setRowHeight(Math.max(table.getRowHeight(), 22));
        table.getAccessibleContext().setAccessibleName(name);
        return table;
    }

    /**
     * Formats a date and time for the tables.
     *
     * @param time the time, or {@code null}
     * @return the formatted time, or "-" if {@code time} is {@code null}
     */
    static String format(LocalDateTime time) { return time == null ? "-" : TIME.format(time); }

    /**
     * Reads a positive whole number from a text field.
     *
     * @param field the field
     * @param name  the field name for the error message
     * @return the number
     * @throws IllegalArgumentException if the text is not a positive whole number
     */
    static int number(JTextField field, String name) {
        try {
            int value = Integer.parseInt(field.getText().trim());
            if (value > 0) return value;
        } catch (NumberFormatException e) { /* falls through to the error below */ }
        throw new IllegalArgumentException("Enter a valid " + name + " (a positive whole number).");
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
