package control;

import Entity.YearlyStallRevenue;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperExportManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.data.JRBeanCollectionDataSource;

/**
 * Control class (singleton) for the Yearly Revenue Report of the market manager.
 * <p>
 * For each year, the report shows the revenue of each stall and its percentage of the market revenue
 * in the same year, ordered by year (ascending). The revenue of a stall in a year is the sum of the
 * confirmed payment allocations to the stall in that year, minus the refunds of its canceled dishes in that year.
 * The PDF version (made with JasperReports) has trend charts. The JSON version is for the accounting firm.
 */
public class ReportControl {
    /** The single instance of this class. */
    private static final ReportControl instance = new ReportControl();
    /** Number of stalls with the highest total revenue that the trend chart shows. */
    public static final int TREND_STALLS = 10;
    /** The JasperReports template, in the same package as this class. */
    static final String REPORT_TEMPLATE = "YearlyRevenueReport.jrxml";
    /** Sums the confirmed payment allocations for each year and stall. */
    static final String SQL_SEL_ALLOCATIONS =
            "SELECT YEAR(p.PaymentDate) AS RevenueYear, a.StallNumber, SUM(a.Amount) AS Total FROM PaymentAllocation a " +
            "INNER JOIN Payment p ON a.PaymentID = p.PaymentID WHERE p.PaymentStatus = 'CONFIRMED' " +
            "GROUP BY YEAR(p.PaymentDate), a.StallNumber";
    /** Sums the refunds for each year and stall. */
    static final String SQL_SEL_REFUNDS =
            "SELECT YEAR(RefundDate) AS RevenueYear, StallNumber, SUM(Amount) AS Total FROM Refund GROUP BY YEAR(RefundDate), StallNumber";
    /** Date format in the report header. */
    private static final DateTimeFormatter GENERATED = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    /** Singleton: use {@link #getInstance()}. */
    private ReportControl() {}
    /** {@return the single instance of this class} */
    public static ReportControl getInstance() { return instance; }

    /**
     * Gets the data of the Yearly Revenue Report.
     *
     * @param employeeId ID of the market manager
     * @return one row for each year and stall with revenue, ordered by year (ascending), then by revenue (descending)
     * @throws IllegalArgumentException if the employee is not a market manager
     * @throws IllegalStateException    if the database cannot be read
     */
    public ArrayList<YearlyStallRevenue> getYearlyRevenue(int employeeId) {
        return Database.transaction(conn -> {
            requireManager(conn, employeeId);
            TreeMap<Integer, TreeMap<Integer, BigDecimal>> revenue = new TreeMap<>();
            addTotals(conn, SQL_SEL_ALLOCATIONS, revenue, BigDecimal.ONE);
            addTotals(conn, SQL_SEL_REFUNDS, revenue, BigDecimal.ONE.negate());
            Map<Integer, String> names = new HashMap<>();
            try (PreparedStatement stmt = conn.prepareStatement("SELECT StallNumber, StallName FROM Stall"); ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) names.put(rs.getInt(1), rs.getString(2));
            }
            ArrayList<YearlyStallRevenue> rows = new ArrayList<>();
            for (Map.Entry<Integer, TreeMap<Integer, BigDecimal>> year : revenue.entrySet()) {
                double market = year.getValue().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add).doubleValue();
                ArrayList<YearlyStallRevenue> stalls = new ArrayList<>();
                for (Map.Entry<Integer, BigDecimal> stall : year.getValue().entrySet()) {
                    stalls.add(new YearlyStallRevenue(year.getKey(), stall.getKey(), names.get(stall.getKey()), stall.getValue().doubleValue(), market));
                }
                stalls.sort(Comparator.comparingDouble(YearlyStallRevenue::getRevenue).reversed()
                        .thenComparingInt(YearlyStallRevenue::getStallNumber));
                rows.addAll(stalls);
            }
            return rows;
        });
    }

    /**
     * Makes the Yearly Revenue Report as a PDF file with JasperReports.
     * The report has a bar chart of the market revenue for each year, a line chart of the revenue trend of
     * the {@value #TREND_STALLS} stalls with the highest total revenue, and a table of all stalls for each year.
     *
     * @param employeeId ID of the market manager
     * @param file       the PDF file to write
     * @return the written file
     * @throws IllegalArgumentException if the employee is not a market manager
     * @throws IllegalStateException    if the database cannot be read or the report cannot be made
     */
    public Path exportYearlyRevenuePdf(int employeeId, Path file) {
        ArrayList<YearlyStallRevenue> rows = getYearlyRevenue(employeeId);
        try (InputStream template = ReportControl.class.getResourceAsStream(REPORT_TEMPLATE)) {
            if (template == null) throw new IllegalStateException("The report template " + REPORT_TEMPLATE + " is missing.");
            JasperReport report = JasperCompileManager.compileReport(template);
            Map<String, Object> parameters = new HashMap<>();
            parameters.put("MARKET_NAME", getMarketName());
            parameters.put("GENERATED_AT", GENERATED.format(LocalDateTime.now()));
            parameters.put("TREND_STALLS", TREND_STALLS);
            parameters.put("TREND_DATA", new JRBeanCollectionDataSource(topStalls(rows)));
            parameters.put("MARKET_DATA", new JRBeanCollectionDataSource(marketTotals(rows)));
            JasperPrint print = JasperFillManager.fillReport(report, parameters, new JRBeanCollectionDataSource(rows));
            JasperExportManager.exportReportToPdfFile(print, file.toString());
            return file;
        } catch (JRException | IOException e) {
            throw new IllegalStateException("Cannot make the PDF report. " + e.getMessage(), e);
        }
    }

    /**
     * Makes the Yearly Revenue Report as a JSON file for the "Mayerowicz &amp; Mendelbaum" accounting firm.
     * The file has one entry for each year (ascending), with the market revenue and the revenue and
     * percentage of each stall. Amounts are rounded to 2 decimal places.
     *
     * @param employeeId ID of the market manager
     * @param file       the JSON file to write
     * @return the written file
     * @throws IllegalArgumentException if the employee is not a market manager
     * @throws IllegalStateException    if the database cannot be read or the file cannot be written
     */
    public Path exportYearlyRevenueJson(int employeeId, Path file) {
        ArrayList<YearlyStallRevenue> rows = getYearlyRevenue(employeeId);
        Map<String, Object> json = new LinkedHashMap<>();
        json.put("report", "Yearly Revenue Report");
        json.put("market", getMarketName());
        json.put("generatedAt", LocalDateTime.now().withNano(0).toString());
        List<Map<String, Object>> years = new ArrayList<>();
        for (YearlyStallRevenue row : rows) {
            if (years.isEmpty() || !years.get(years.size() - 1).get("year").equals(row.getYear())) {
                Map<String, Object> year = new LinkedHashMap<>();
                year.put("year", row.getYear());
                year.put("marketRevenue", round(row.getMarketRevenue()));
                year.put("stalls", new ArrayList<Map<String, Object>>());
                years.add(year);
            }
            Map<String, Object> stall = new LinkedHashMap<>();
            stall.put("stallNumber", row.getStallNumber());
            stall.put("stallName", row.getStallName());
            stall.put("revenue", round(row.getRevenue()));
            stall.put("percentOfMarket", round(row.getPercentOfMarket()));
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> stalls = (List<Map<String, Object>>) years.get(years.size() - 1).get("stalls");
            stalls.add(stall);
        }
        json.put("years", years);
        try {
            new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT).writeValue(file.toFile(), json);
            return file;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot write the JSON file. " + e.getMessage(), e);
        }
    }

    /**
     * Selects the rows of the {@value #TREND_STALLS} stalls with the highest total revenue over all years.
     *
     * @param rows all report rows
     * @return the rows of these stalls, ordered by year
     */
    List<YearlyStallRevenue> topStalls(List<YearlyStallRevenue> rows) {
        Map<Integer, Double> totals = new HashMap<>();
        for (YearlyStallRevenue row : rows) totals.merge(row.getStallNumber(), row.getRevenue(), Double::sum);
        Set<Integer> top = new HashSet<>(totals.entrySet().stream()
                .sorted(Map.Entry.<Integer, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .limit(TREND_STALLS).map(Map.Entry::getKey).toList());
        return rows.stream().filter(r -> top.contains(r.getStallNumber())).toList();
    }

    /**
     * Makes one row for each year with the market revenue, for the market chart.
     *
     * @param rows all report rows
     * @return one row for each year (stall number 0, revenue = market revenue)
     */
    private List<YearlyStallRevenue> marketTotals(List<YearlyStallRevenue> rows) {
        Map<Integer, YearlyStallRevenue> years = new TreeMap<>();
        for (YearlyStallRevenue row : rows) {
            years.putIfAbsent(row.getYear(), new YearlyStallRevenue(row.getYear(), 0, "Market", row.getMarketRevenue(), row.getMarketRevenue()));
        }
        return new ArrayList<>(years.values());
    }

    /**
     * Adds the totals of a query (year, stall, amount) to the revenue map.
     *
     * @param conn    open connection
     * @param sql     query that returns RevenueYear, StallNumber and Total
     * @param revenue revenue for each year and stall
     * @param sign    1 to add the totals, -1 to subtract them
     * @throws SQLException if the query fails
     */
    private void addTotals(Connection conn, String sql, TreeMap<Integer, TreeMap<Integer, BigDecimal>> revenue, BigDecimal sign) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(sql); ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                revenue.computeIfAbsent(rs.getInt("RevenueYear"), y -> new TreeMap<>())
                        .merge(rs.getInt("StallNumber"), rs.getBigDecimal("Total").multiply(sign), BigDecimal::add);
            }
        }
    }

    /** {@return the market name} */
    private String getMarketName() {
        return Database.transaction(conn -> {
            try (PreparedStatement stmt = conn.prepareStatement("SELECT MarketName FROM Market"); ResultSet rs = stmt.executeQuery()) {
                return rs.next() ? rs.getString(1) : "FoodHub Market";
            }
        });
    }

    /**
     * Checks that an employee is a market manager.
     *
     * @param conn       open connection
     * @param employeeId ID of the employee
     * @throws IllegalArgumentException if the employee is not a market manager
     * @throws SQLException             if the query fails
     */
    private void requireManager(Connection conn, int employeeId) throws SQLException {
        if (!KitchenControl.staffRole(conn, employeeId).equals("MARKET_MANAGER")) {
            throw new IllegalArgumentException("Only a market manager can make the Yearly Revenue Report.");
        }
    }

    /**
     * Rounds an amount to 2 decimal places.
     *
     * @param value the amount
     * @return the rounded amount
     */
    private static BigDecimal round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}
