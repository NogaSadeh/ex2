package Entity;

/**
 * Entity: one row of the Yearly Revenue Report: the revenue of one stall in one year,
 * and its percentage of the market revenue in that year.
 * <p>
 * Revenue = confirmed payment allocations to the stall minus refunds of its canceled dishes.
 */
public class YearlyStallRevenue {
    /** The year. */
    private final int year;
    /** Stall number. */
    private final int stallNumber;
    /** Stall name. */
    private final String stallName;
    /** Revenue of the stall in the year. */
    private final double revenue;
    /** Revenue of the whole market in the year. */
    private final double marketRevenue;

    /**
     * Creates a report row.
     *
     * @param year          the year
     * @param stallNumber   stall number
     * @param stallName     stall name
     * @param revenue       revenue of the stall in the year
     * @param marketRevenue revenue of the whole market in the year
     */
    public YearlyStallRevenue(int year, int stallNumber, String stallName, double revenue, double marketRevenue) {
        this.year = year;
        this.stallNumber = stallNumber;
        this.stallName = stallName;
        this.revenue = revenue;
        this.marketRevenue = marketRevenue;
    }

    /** {@return the year} */
    public int getYear() { return year; }
    /** {@return the stall number} */
    public int getStallNumber() { return stallNumber; }
    /** {@return the stall name} */
    public String getStallName() { return stallName; }
    /** {@return the revenue of the stall in the year} */
    public double getRevenue() { return revenue; }
    /** {@return the revenue of the whole market in the year} */
    public double getMarketRevenue() { return marketRevenue; }
    /** {@return the percentage of the stall revenue out of the market revenue in the year (0 if the market revenue is 0)} */
    public double getPercentOfMarket() { return marketRevenue == 0 ? 0 : revenue * 100 / marketRevenue; }
}
