package Entity;

import java.util.Objects;

/**
 * Entity: an ingredient in the ingredient catalog.
 * <p>
 * Dishes contain ingredients, and allergens are linked to the ingredients that trigger them.
 */
public class Ingredient {
    /** Unique ingredient ID. Primary key. The value 0 means that the ingredient is not saved yet. */
    private int ingredientId;
    /** Ingredient name. */
    private String ingredientName;

    /**
     * Creates an ingredient.
     *
     * @param ingredientId   unique ingredient ID, or 0 for a new ingredient
     * @param ingredientName ingredient name
     */
    public Ingredient(int ingredientId, String ingredientName) {
        this.ingredientId = ingredientId;
        this.ingredientName = ingredientName;
    }

    /** {@return the ingredient ID, or 0 if the ingredient is not saved yet} */
    public int getIngredientId() { return ingredientId; }
    /**
     * Sets the new ingredient ID.
     *
     * @param ingredientId the new ingredient ID
     */
    public void setIngredientId(int ingredientId) { this.ingredientId = ingredientId; }

    /** {@return the ingredient name} */
    public String getIngredientName() { return ingredientName; }
    /**
     * Sets the new ingredient name.
     *
     * @param ingredientName the new ingredient name
     */
    public void setIngredientName(String ingredientName) { this.ingredientName = ingredientName; }

    /** {@return the text "id - name"} */
    @Override
    public String toString() {
        return ingredientId + " - " + ingredientName;
    }

    /**
     * Two ingredients are equal when they have the same ingredient ID.
     *
     * @param o the object to compare
     * @return {@code true} if {@code o} is an ingredient with the same ID
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Ingredient)) return false;
        Ingredient that = (Ingredient) o;
        return ingredientId == that.ingredientId;
    }

    /** {@return a hash code based on the ingredient ID} */
    @Override
    public int hashCode() {
        return Objects.hash(ingredientId);
    }
}