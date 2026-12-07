package Entity;

import java.util.ArrayList;

/**
 * Entity: a dish that a stall sells.
 * <p>
 * A dish has a name, a food type, an image, a price and a list of ingredients.
 * The vision service generates the first ingredient list from the dish image.
 * The stall representative then confirms or edits the list. The field
 * {@link #getIngredientStatus() ingredientStatus} records this review step.
 */
public class Dish {
    /** Unique dish ID. Primary key. The value 0 means that the dish is not saved yet. */
    private int dishId;
    /** Number of the stall that sells this dish. */
    private int stallNumber;
    /** Dish name. */
    private String name;
    /** Food type, for example pizza, sushi or burger. */
    private String foodType;
    /** Path of the dish image file. */
    private String imagePath;
    /** Dish price. */
    private double price;
    /**
     * Review status of the ingredient list: {@code GENERATED} (from the vision service),
     * {@code CONFIRMED} (accepted by the representative) or {@code EDITED} (changed by the representative).
     */
    private String ingredientStatus = "GENERATED";
    /** Ingredients of this dish. */
    private ArrayList<Ingredient> ingredients;

    /**
     * Creates a dish with an empty ingredient list and the status {@code GENERATED}.
     *
     * @param dishId      unique dish ID, or 0 for a new dish
     * @param stallNumber number of the stall that sells the dish
     * @param name        dish name
     * @param foodType    food type
     * @param imagePath   path of the dish image
     * @param price       dish price
     */
    public Dish(int dishId, int stallNumber, String name, String foodType, String imagePath, double price) {
        this.dishId = dishId;
        this.stallNumber = stallNumber;
        this.name = name;
        this.foodType = foodType;
        this.imagePath = imagePath;
        this.price = price;
        this.ingredients = new ArrayList<>();
    }

    /** {@return the dish ID, or 0 if the dish is not saved yet} */
    public int getDishId() { return dishId; }
    /**
     * Sets the new dish ID.
     *
     * @param dishId the new dish ID
     */
    public void setDishId(int dishId) { this.dishId = dishId; }

    /** {@return the number of the stall that sells this dish} */
    public int getStallNumber() { return stallNumber; }
    /**
     * Sets the number of the stall that sells this dish.
     *
     * @param stallNumber the number of the stall that sells this dish
     */
    public void setStallNumber(int stallNumber) { this.stallNumber = stallNumber; }

    /** {@return the dish name} */
    public String getName() { return name; }
    /**
     * Sets the new dish name.
     *
     * @param name the new dish name
     */
    public void setName(String name) { this.name = name; }

    /** {@return the food type} */
    public String getFoodType() { return foodType; }
    /**
     * Sets the new food type.
     *
     * @param foodType the new food type
     */
    public void setFoodType(String foodType) { this.foodType = foodType; }

    /** {@return the path of the dish image} */
    public String getImagePath() { return imagePath; }
    /**
     * Sets the new path of the dish image.
     *
     * @param imagePath the new path of the dish image
     */
    public void setImagePath(String imagePath) { this.imagePath = imagePath; }

    /** {@return the dish price} */
    public double getPrice() { return price; }
    /**
     * Sets the new dish price.
     *
     * @param price the new dish price
     */
    public void setPrice(double price) { this.price = price; }

    /** {@return the review status of the ingredient list: GENERATED, CONFIRMED or EDITED} */
    public String getIngredientStatus() { return ingredientStatus; }
    /**
     * Sets the new review status: GENERATED, CONFIRMED or EDITED.
     *
     * @param ingredientStatus the new review status: GENERATED, CONFIRMED or EDITED
     */
    public void setIngredientStatus(String ingredientStatus) { this.ingredientStatus = ingredientStatus; }

    /** {@return the live list of ingredients of this dish} */
    public ArrayList<Ingredient> getIngredients() { return ingredients; }
    /**
     * Sets the new list of ingredients of this dish.
     *
     * @param ingredients the new list of ingredients of this dish
     */
    public void setIngredients(ArrayList<Ingredient> ingredients) { this.ingredients = ingredients; }

    /** {@return the text "name (foodType)"} */
    @Override
    public String toString() {
        return name + " (" + foodType + ")";
    }

    /**
     * Two dishes are equal when they have the same dish ID.
     *
     * @param obj the object to compare
     * @return {@code true} if {@code obj} is a dish with the same ID
     */
    @Override
    public boolean equals(Object obj) {
        return this == obj || obj instanceof Dish && dishId == ((Dish) obj).dishId;
    }

    /** {@return a hash code based on the dish ID} */
    @Override
    public int hashCode() { return Integer.hashCode(dishId); }
}
