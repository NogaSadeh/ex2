package Entity;

import java.time.LocalDate;
import java.util.ArrayList;

/**
 * Entity: one version of the official allergen catalog from the Ministry of Health.
 * <p>
 * The system reads the catalog from an XML file and imports it. A catalog has an ID,
 * the date of its last update, and its allergens. This class is immutable.
 */
public class AllergenCatalog {
    /** Unique catalog ID. Primary key. */
    private final int catalogId;
    /** Date of the last update of this catalog. An older version cannot replace a newer one. */
    private final LocalDate lastUpdated;
    /** Allergens in this catalog. */
    private final ArrayList<Allergen> allergens;

    /**
     * Creates a catalog. The constructor copies the list of allergens.
     *
     * @param catalogId   unique catalog ID
     * @param lastUpdated date of the last update
     * @param allergens   allergens in the catalog
     */
    public AllergenCatalog(int catalogId, LocalDate lastUpdated, ArrayList<Allergen> allergens) {
        this.catalogId = catalogId;
        this.lastUpdated = lastUpdated;
        this.allergens = new ArrayList<>(allergens);
    }

    /** {@return the unique catalog ID} */
    public int getCatalogId() { return catalogId; }
    /** {@return the date of the last update} */
    public LocalDate getLastUpdated() { return lastUpdated; }
    /** {@return a copy of the list of allergens in this catalog} */
    public ArrayList<Allergen> getAllergens() { return new ArrayList<>(allergens); }

    /**
     * Two catalogs are equal when they have the same catalog ID.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is a catalog with the same ID
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof AllergenCatalog && catalogId == ((AllergenCatalog) obj).catalogId;
    }

    /** {@return a hash code based on the catalog ID} */
    @Override
    public int hashCode() { return Integer.hashCode(catalogId); }

    /** {@return the text "catalogId - lastUpdated"} */
    @Override
    public String toString() { return catalogId + " - " + lastUpdated; }
}
