/**
 * FoodHub Market: the sub-system that manages dishes, ingredients and allergens.
 * <p>
 * The code follows the Entity-Control-Boundary pattern:
 * <ul>
 *   <li>{@code Entity}: the data classes (Stall, Dish, Ingredient, Allergen, AllergenCatalog);</li>
 *   <li>{@code control}: the logic and the Microsoft Access database access (UCanAccess);</li>
 *   <li>{@code boundary}: the Swing user interface. The entry point is {@code boundary.FoodHubApp}.</li>
 * </ul>
 */
module FoodHub {
    requires java.sql;
    requires java.xml;
    requires java.desktop;
}
