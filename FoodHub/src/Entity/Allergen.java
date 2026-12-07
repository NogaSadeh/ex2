package Entity;

import java.util.ArrayList;

/**
 * Entity: an allergen from the Ministry of Health allergen catalog.
 * <p>
 * An allergen has a unique code, a name and a description. It is linked to the
 * ingredients that trigger it. The system uses these links to generate allergen
 * warnings and declarations for a dish.
 */
public class Allergen {
    /** Unique allergen code from the catalog, for example {@code GLUTEN}. Primary key. */
    private String allergenCode;
    /** Display name of the allergen. */
    private String name;
    /** Description of the allergen, shown in the allergen declaration. */
    private String description;
    /** ID of the catalog that supplied this allergen. */
    private int catalogId;
    /** Ingredients that contain this allergen. */
    private ArrayList<Ingredient> triggeringIngredients;

    /**
     * Creates an allergen with an empty list of triggering ingredients.
     *
     * @param allergenCode unique allergen code
     * @param name         allergen name
     * @param description  allergen description
     * @param catalogId    ID of the catalog that supplied the allergen
     */
    public Allergen(String allergenCode, String name, String description, int catalogId) {
        this.allergenCode = allergenCode;
        this.name = name;
        this.description = description;
        this.catalogId = catalogId;
        this.triggeringIngredients = new ArrayList<>();
    }

    /** {@return the unique allergen code} */
    public String getAllergenCode() { return allergenCode; }
    /**
     * Sets the new unique allergen code.
     *
     * @param allergenCode the new unique allergen code
     */
    public void setAllergenCode(String allergenCode) { this.allergenCode = allergenCode; }

    /** {@return the allergen name} */
    public String getName() { return name; }
    /**
     * Sets the new allergen name.
     *
     * @param name the new allergen name
     */
    public void setName(String name) { this.name = name; }

    /** {@return the allergen description} */
    public String getDescription() { return description; }
    /**
     * Sets the new allergen description.
     *
     * @param description the new allergen description
     */
    public void setDescription(String description) { this.description = description; }

    /** {@return the ID of the catalog that supplied this allergen} */
    public int getCatalogId() { return catalogId; }
    /**
     * Sets the ID of the catalog that supplied this allergen.
     *
     * @param catalogId the ID of the catalog that supplied this allergen
     */
    public void setCatalogId(int catalogId) { this.catalogId = catalogId; }

    /** {@return the live list of ingredients that trigger this allergen} */
    public ArrayList<Ingredient> getTriggeringIngredients() { return triggeringIngredients; }
    /**
     * Sets the new list of ingredients that trigger this allergen.
     *
     * @param list the new list of ingredients that trigger this allergen
     */
    public void setTriggeringIngredients(ArrayList<Ingredient> list) { this.triggeringIngredients = list; }

    /** {@return the text "code - name"} */
    @Override
    public String toString() {
        return allergenCode + " - " + name;
    }

    /**
     * Two allergens are equal when they have the same allergen code.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is an allergen with the same code
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof Allergen
                && java.util.Objects.equals(allergenCode, ((Allergen) obj).allergenCode);
    }

    /** {@return a hash code based on the allergen code} */
    @Override
    public int hashCode() { return java.util.Objects.hashCode(allergenCode); }
}
