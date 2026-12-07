package boundary;

import Entity.YearlyStallRevenue;
import control.ReportControl;
import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.FlowLayout;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BiFunction;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

/**
 * Boundary: the "Reports" tab, used by the market manager.
 * <p>
 * The manager enters an employee ID and shows the Yearly Revenue Report data: for each year (ascending),
 * the revenue of each stall and its percentage of the market revenue. The manager can save the report as a
 * PDF file (with trend charts) and as a JSON file for the "Mayerowicz &amp; Mendelbaum" accounting firm.
 */
class ReportPanel extends JPanel {
    /** The main window. */
    private final FoodHubApp app;
    /** Control class for reports. */
    private final ReportControl control = ReportControl.getInstance();
    /** Employee ID field. */
    private final JTextField employee = new JTextField(8);
    /** The report rows. */
    private final DefaultTableModel model = FoodHubApp.readOnlyModel("Year", "Stall no.", "Stall name", "Revenue", "% of market revenue");

    /**
     * Creates the tab.
     *
     * @param app the main window
     */
    ReportPanel(FoodHubApp app) {
        super(new BorderLayout(12, 12));
        this.app = app;
        setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEADING));
        FoodHubApp.label(top, "Market manager employee ID", employee);
        JButton showData = new JButton("Show Yearly Revenue Report");
        top.add(showData);
        add(top, BorderLayout.NORTH);
        JTable table = FoodHubApp.table(model, "Yearly Revenue Report");
        table.setAutoCreateRowSorter(true);
        add(new JScrollPane(table), BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        JButton pdf = new JButton("Save as PDF...");
        JButton json = new JButton("Save JSON for the accounting firm...");
        actions.add(pdf); actions.add(json);
        add(actions, BorderLayout.SOUTH);
        showData.addActionListener(e -> app.perform(() -> {
            int id = FoodHubApp.number(employee, "employee ID");
            app.runTask("Calculating the yearly revenue...", () -> control.getYearlyRevenue(id), rows -> {
                model.setRowCount(0);
                for (YearlyStallRevenue row : rows) {
                    model.addRow(new Object[] {row.getYear(), row.getStallNumber(), row.getStallName(),
                            String.format("%,.2f", row.getRevenue()), String.format("%.2f%%", row.getPercentOfMarket())});
                }
            });
        }));
        employee.addActionListener(e -> showData.doClick());
        pdf.addActionListener(e -> app.perform(() -> save("YearlyRevenueReport.pdf", "PDF files", "pdf", control::exportYearlyRevenuePdf, true)));
        json.addActionListener(e -> app.perform(() -> save("YearlyRevenueReport.json", "JSON files", "json", control::exportYearlyRevenueJson, false)));
    }

    /**
     * Asks for a file name and saves the report in a background task.
     *
     * @param name        suggested file name
     * @param description file type description
     * @param extension   file extension
     * @param export      the export method of {@link ReportControl}
     * @param open        {@code true} to open the file after it is saved
     */
    private void save(String name, String description, String extension, BiFunction<Integer, Path, Path> export, boolean open) {
        int id = FoodHubApp.number(employee, "employee ID");
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File(name));
        chooser.setFileFilter(new FileNameExtensionFilter(description, extension));
        if (chooser.showSaveDialog(app) != JFileChooser.APPROVE_OPTION) return;
        File chosen = chooser.getSelectedFile();
        Path file = chosen.getName().toLowerCase().endsWith("." + extension) ? chosen.toPath() : Path.of(chosen.getPath() + "." + extension);
        app.runTask("Making the report...", () -> export.apply(id, file), saved -> {
            app.setStatus("Saved " + saved);
            if (open && Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
                try { Desktop.getDesktop().open(saved.toFile()); }
                catch (IOException ex) { JOptionPane.showMessageDialog(app, "The report was saved to " + saved + ", but it cannot be opened: " + ex.getMessage()); }
            } else {
                JOptionPane.showMessageDialog(app, "The report was saved to " + saved + ".");
            }
        });
    }
}
