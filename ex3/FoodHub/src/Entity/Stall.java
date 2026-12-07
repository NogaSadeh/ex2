package Entity;

import java.time.LocalDateTime;

/**
 * Entity: a food stall in the FoodHub market.
 * <p>
 * A stall has a unique number, a name and a location: the floor number and the
 * (x, y) position on that floor. Stall representatives manage the dishes of their stalls.
 */
public class Stall {
    /** Unique stall number. Primary key. */
    private int stallNumber;
    /** Stall name. */
    private String name;
    /** Floor number of the stall. */
    private int floor;
    /** X position of the stall on its floor. */
    private double x;
    /** Y position of the stall on its floor. */
    private double y;
    /** Time when the stall stopped its kitchen operations, or {@code null} if the kitchen works. */
    private LocalDateTime pausedSince;

    /**
     * Creates a stall.
     *
     * @param stallNumber unique stall number
     * @param name        stall name
     * @param floor       floor number
     * @param x           x position on the floor
     * @param y           y position on the floor
     */
    public Stall(int stallNumber, String name, int floor, double x, double y) {
        this.stallNumber = stallNumber;
        this.name = name;
        this.floor = floor;
        this.x = x;
        this.y = y;
    }

    /** {@return the unique stall number} */
    public int getStallNumber() { return stallNumber; }
    /** {@return the stall name} */
    public String getName() { return name; }
    /** {@return the floor number} */
    public int getFloor() { return floor; }
    /** {@return the x position on the floor} */
    public double getX() { return x; }
    /** {@return the y position on the floor} */
    public double getY() { return y; }
    /**
     * Sets the new stall number.
     *
     * @param stallNumber the new stall number
     */
    public void setStallNumber(int stallNumber) { this.stallNumber = stallNumber; }
    /**
     * Sets the new stall name.
     *
     * @param name the new stall name
     */
    public void setName(String name) { this.name = name; }
    /**
     * Sets the new floor number.
     *
     * @param floor the new floor number
     */
    public void setFloor(int floor) { this.floor = floor; }
    /**
     * Sets the new x position on the floor.
     *
     * @param x the new x position on the floor
     */
    public void setX(double x) { this.x = x; }
    /**
     * Sets the new y position on the floor.
     *
     * @param y the new y position on the floor
     */
    public void setY(double y) { this.y = y; }
    /** {@return the time when the kitchen stopped, or {@code null} if the kitchen works} */
    public LocalDateTime getPausedSince() { return pausedSince; }
    /**
     * Sets the time when the kitchen stopped.
     *
     * @param pausedSince the pause start time, or {@code null} if the kitchen works
     */
    public void setPausedSince(LocalDateTime pausedSince) { this.pausedSince = pausedSince; }
    /** {@return {@code true} if the kitchen of the stall is paused} */
    public boolean isPaused() { return pausedSince != null; }

    /** {@return the text "number - name (Floor n)"} */
    @Override
    public String toString() {
        return stallNumber + " - " + name + " (Floor " + floor + ")";
    }

    /**
     * Two stalls are equal when they have the same stall number.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is a stall with the same number
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof Stall && stallNumber == ((Stall) obj).stallNumber;
    }

    /** {@return a hash code based on the stall number} */
    @Override
    public int hashCode() { return Integer.hashCode(stallNumber); }
}
