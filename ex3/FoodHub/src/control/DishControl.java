package control;

import Entity.Allergen;
import Entity.Dish;
import Entity.Ingredient;
import Entity.Stall;
import java.sql.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Control class (singleton) for stalls, dishes, ingredients and allergen warnings.
 * <p>
 * Only a representative of a stall can add, update or delete the dishes of that stall.
 * Each change runs in one database transaction.
 * Read methods throw {@link IllegalStateException} if the database cannot be read.
 */
public class DishControl {
    /** The single instance of this class. */
    private static final DishControl instance = new DishControl();
    /** Selects all stalls, ordered by stall number. */
    public static final String SQL_SEL_STALLS =
            "SELECT StallNumber, StallName, FloorNumber, XCoord, YCoord FROM Stall ORDER BY StallNumber";
    /** Selects the dishes of one stall, ordered by dish name. Parameter: stall number. */
    public static final String SQL_SEL_DISHES_BY_STALL =
            "SELECT DishID, StallNumber, DishName, FoodType, ImagePath, Price, IngredientStatus FROM Dish WHERE StallNumber = ? ORDER BY DishName";
    /** Selects the ingredients of one dish, ordered by name. Parameter: dish ID. */
    public static final String SQL_SEL_INGREDIENTS_BY_DISH =
            "SELECT i.IngredientID, i.IngredientName FROM Ingredient i " +
            "INNER JOIN DishIngredient di ON i.IngredientID = di.IngredientID WHERE di.DishID = ? ORDER BY i.IngredientName";
    /** Selects all ingredients in the catalog, ordered by name. */
    public static final String SQL_SEL_ALL_INGREDIENTS =
            "SELECT IngredientID, IngredientName FROM Ingredient ORDER BY IngredientName";
    /** Inserts a dish. */
    public static final String SQL_INS_DISH =
            "INSERT INTO Dish (DishName, FoodType, ImagePath, Price, IngredientStatus, DishID, StallNumber) VALUES (?, ?, ?, ?, ?, ?, ?)";
    /** Updates a dish of a given stall. */
    public static final String SQL_UPD_DISH =
            "UPDATE Dish SET DishName = ?, FoodType = ?, ImagePath = ?, Price = ?, IngredientStatus = ? WHERE DishID = ? AND StallNumber = ?";
    /** Deletes a dish of a given stall. */
    public static final String SQL_DEL_DISH = "DELETE FROM Dish WHERE DishID = ? AND StallNumber = ?";
    /** Links an ingredient to a dish. */
    public static final String SQL_INS_DISH_INGREDIENT = "INSERT INTO DishIngredient (DishID, IngredientID) VALUES (?, ?)";
    /** Removes all ingredient links of a dish. */
    public static final String SQL_DEL_DISH_INGREDIENTS = "DELETE FROM DishIngredient WHERE DishID = ?";

    /** Singleton: use {@link #getInstance()}. */
    private DishControl() {}
    /** {@return the single instance of this class} */
    public static DishControl getInstance() { return instance; }

    /**
     * Gets all stalls in the market.
     *
     * @return all stalls, ordered by stall number
     */
    public ArrayList<Stall> getAllStalls() {
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(SQL_SEL_STALLS)) {
            return readStalls(stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Gets the stalls that an employee represents.
     *
     * @param employeeId ID of the stall representative
     * @return the stalls of this representative, ordered by stall number; empty if there are none
     */
    public ArrayList<Stall> getStallsForRepresentative(int employeeId) {
        String sql = "SELECT s.StallNumber, s.StallName, s.FloorNumber, s.XCoord, s.YCoord FROM Stall s " +
                "INNER JOIN StallRepresentative r ON s.StallNumber=r.StallNumber WHERE r.EmployeeID=? ORDER BY s.StallNumber";
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setInt(1, employeeId);
            return readStalls(stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Runs a stall query and converts the rows to {@link Stall} objects.
     *
     * @param stmt prepared query that returns stall columns
     * @return the stalls
     * @throws SQLException if the query fails
     */
    private ArrayList<Stall> readStalls(PreparedStatement stmt) throws SQLException {
        ArrayList<Stall> stalls = new ArrayList<>();
        try (ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) stalls.add(new Stall(rs.getInt("StallNumber"), rs.getString("StallName"),
                    rs.getInt("FloorNumber"), rs.getDouble("XCoord"), rs.getDouble("YCoord")));
        }
        return stalls;
    }

    /**
     * Gets the dishes of a stall, each with its ingredient list.
     *
     * @param stallNumber number of the stall
     * @return the dishes, ordered by dish name
     */
    public ArrayList<Dish> getDishesByStall(int stallNumber) {
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(SQL_SEL_DISHES_BY_STALL)) {
            stmt.setInt(1, stallNumber);
            ArrayList<Dish> dishes = new ArrayList<>();
            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    Dish dish = new Dish(rs.getInt("DishID"), rs.getInt("StallNumber"), rs.getString("DishName"),
                            rs.getString("FoodType"), rs.getString("ImagePath"), rs.getDouble("Price"));
                    dish.setIngredientStatus(rs.getString("IngredientStatus"));
                    dish.setIngredients(readIngredients(conn, dish.getDishId()));
                    dishes.add(dish);
                }
            }
            return dishes;
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Gets the ingredients of a dish.
     *
     * @param dishId ID of the dish
     * @return the ingredients, ordered by name
     */
    public ArrayList<Ingredient> getIngredientsForDish(int dishId) {
        try (Connection conn = Database.open()) {
            return readIngredients(conn, dishId);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Reads the ingredients of a dish on an open connection.
     *
     * @param conn   open connection
     * @param dishId ID of the dish
     * @return the ingredients of the dish
     * @throws SQLException if the query fails
     */
    private ArrayList<Ingredient> readIngredients(Connection conn, int dishId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(SQL_SEL_INGREDIENTS_BY_DISH)) {
            stmt.setInt(1, dishId);
            return readIngredients(stmt);
        }
    }

    /**
     * Runs an ingredient query and converts the rows to {@link Ingredient} objects.
     *
     * @param stmt prepared query that returns the IngredientID and IngredientName columns
     * @return the ingredients
     * @throws SQLException if the query fails
     */
    private ArrayList<Ingredient> readIngredients(PreparedStatement stmt) throws SQLException {
        ArrayList<Ingredient> ingredients = new ArrayList<>();
        try (ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) ingredients.add(new Ingredient(rs.getInt("IngredientID"), rs.getString("IngredientName")));
        }
        return ingredients;
    }

    /**
     * Gets all ingredients in the ingredient catalog.
     *
     * @return all ingredients, ordered by name
     */
    public ArrayList<Ingredient> getAllIngredients() {
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(SQL_SEL_ALL_INGREDIENTS)) {
            return readIngredients(stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Adds a new dish and its ingredient links. The new dish ID is the highest
     * existing ID plus 1. On success, the method sets this ID in {@code dish}.
     *
     * @param dish       the new dish
     * @param employeeId ID of the stall representative who adds the dish
     * @return {@code true} when the dish is saved
     * @throws IllegalArgumentException if the dish is not valid or the employee is not a representative of the stall
     * @throws IllegalStateException    if a database error occurs
     */
    public boolean addDish(Dish dish, int employeeId) {
        validateDish(dish);
        int id = Database.transaction(conn -> {
            requireRepresentative(conn, dish.getStallNumber(), employeeId);
            int nextId;
            try (PreparedStatement stmt = conn.prepareStatement("SELECT MAX(DishID) FROM Dish"); ResultSet rs = stmt.executeQuery()) {
                rs.next(); nextId = Math.addExact(rs.getInt(1), 1);
            }
            try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_DISH)) {
                bindDish(stmt, dish, nextId);
                stmt.executeUpdate();
            }
            saveIngredients(conn, nextId, dish.getIngredients());
            return nextId;
        });
        dish.setDishId(id);
        return true;
    }

    /**
     * Updates a dish and replaces its ingredient links.
     *
     * @param dish       the dish with the new values; its ID and stall number identify the row
     * @param employeeId ID of the stall representative who updates the dish
     * @return {@code true} when the dish is saved
     * @throws IllegalArgumentException if the dish is not valid, is not found in the stall,
     *                                  or the employee is not a representative of the stall
     * @throws IllegalStateException    if a database error occurs
     */
    public boolean updateDish(Dish dish, int employeeId) {
        validateDish(dish);
        Validation.positive(dish.getDishId(), "Dish ID");
        return Database.transaction(conn -> {
            requireRepresentative(conn, dish.getStallNumber(), employeeId);
            try (PreparedStatement stmt = conn.prepareStatement(SQL_UPD_DISH)) {
                bindDish(stmt, dish, dish.getDishId());
                if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("Dish not found in this stall. Reload the dish list.");
            }
            saveIngredients(conn, dish.getDishId(), dish.getIngredients());
            return true;
        });
    }

    /**
     * Sets the parameters of {@link #SQL_INS_DISH} or {@link #SQL_UPD_DISH} from a dish.
     *
     * @param stmt the insert or update statement
     * @param dish the dish
     * @param id   the dish ID to use
     * @throws SQLException if a parameter cannot be set
     */
    private void bindDish(PreparedStatement stmt, Dish dish, int id) throws SQLException {
        stmt.setString(1, dish.getName().trim());
        stmt.setString(2, dish.getFoodType().trim());
        stmt.setString(3, dish.getImagePath().trim());
        stmt.setBigDecimal(4, java.math.BigDecimal.valueOf(dish.getPrice()));
        stmt.setString(5, dish.getIngredientStatus());
        stmt.setInt(6, id);
        stmt.setInt(7, dish.getStallNumber());
    }

    /**
     * Replaces the ingredient links of a dish.
     *
     * @param conn        connection of the current transaction
     * @param dishId      ID of the dish
     * @param ingredients the new ingredient list
     * @throws SQLException if a database error occurs
     */
    private void saveIngredients(Connection conn, int dishId, ArrayList<Ingredient> ingredients) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement(SQL_DEL_DISH_INGREDIENTS)) {
            stmt.setInt(1, dishId); stmt.executeUpdate();
        }
        try (PreparedStatement stmt = conn.prepareStatement(SQL_INS_DISH_INGREDIENT)) {
            for (Ingredient ingredient : ingredients) {
                stmt.setInt(1, dishId); stmt.setInt(2, ingredient.getIngredientId()); stmt.executeUpdate();
            }
        }
    }

    /**
     * Deletes a dish and its ingredient links.
     *
     * @param dishId      ID of the dish
     * @param stallNumber number of the stall that sells the dish
     * @param employeeId  ID of the stall representative who deletes the dish
     * @return {@code true} if the dish was deleted; {@code false} if it was not found in the stall
     * @throws IllegalArgumentException if the employee is not a representative of the stall
     * @throws IllegalStateException    if a database error occurs
     */
    public boolean deleteDish(int dishId, int stallNumber, int employeeId) {
        Validation.positive(dishId, "Dish ID");
        return Database.transaction(conn -> {
            requireRepresentative(conn, stallNumber, employeeId);
            try (PreparedStatement stmt = conn.prepareStatement("SELECT DishID FROM Dish WHERE DishID=? AND StallNumber=?")) {
                stmt.setInt(1, dishId); stmt.setInt(2, stallNumber);
                try (ResultSet rs = stmt.executeQuery()) { if (!rs.next()) return false; }
            }
            try (PreparedStatement stmt = conn.prepareStatement(SQL_DEL_DISH_INGREDIENTS)) {
                stmt.setInt(1, dishId); stmt.executeUpdate();
            }
            try (PreparedStatement stmt = conn.prepareStatement(SQL_DEL_DISH)) {
                stmt.setInt(1, dishId); stmt.setInt(2, stallNumber);
                return stmt.executeUpdate() == 1;
            }
        });
    }

    /**
     * Checks that an employee is a representative of a stall.
     *
     * @param conn        connection of the current transaction
     * @param stallNumber number of the stall
     * @param employeeId  ID of the employee
     * @throws IllegalArgumentException if the employee is not a representative of the stall
     * @throws SQLException             if a database error occurs
     */
    private void requireRepresentative(Connection conn, int stallNumber, int employeeId) throws SQLException {
        try (PreparedStatement stmt = conn.prepareStatement("SELECT EmployeeID FROM StallRepresentative WHERE StallNumber=? AND EmployeeID=?")) {
            stmt.setInt(1, stallNumber); stmt.setInt(2, employeeId);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) throw new IllegalArgumentException("This employee is not a representative of the selected stall.");
            }
        }
    }

    /**
     * Checks a dish before it is saved: stall number, text lengths, price (a valid Access
     * currency value), ingredient review status, and unique positive ingredient IDs.
     *
     * @param dish the dish to check
     * @throws IllegalArgumentException if a value is not valid
     */
    private void validateDish(Dish dish) {
        if (dish == null) throw new IllegalArgumentException("Select a dish.");
        Validation.positive(dish.getStallNumber(), "Stall number");
        Validation.text(dish.getName(), "Dish name", 100);
        Validation.text(dish.getFoodType(), "Food type", 45);
        Validation.text(dish.getImagePath(), "Image path", 220);
        if (!Double.isFinite(dish.getPrice()) || dish.getPrice() < 0 || dish.getPrice() > 922337203685477.5807
                || java.math.BigDecimal.valueOf(dish.getPrice()).stripTrailingZeros().scale() > 4) {
            throw new IllegalArgumentException("Price must be a non-negative Access currency value with up to four decimal places.");
        }
        if (dish.getIngredientStatus() == null || !List.of("GENERATED", "CONFIRMED", "EDITED").contains(dish.getIngredientStatus())) {
            throw new IllegalArgumentException("Select an ingredient review status.");
        }
        if (dish.getIngredients() == null) throw new IllegalArgumentException("Supply an ingredient list.");
        HashSet<Integer> ids = new HashSet<>();
        for (Ingredient ingredient : dish.getIngredients()) {
            if (ingredient == null || ingredient.getIngredientId() <= 0 || !ids.add(ingredient.getIngredientId())) {
                throw new IllegalArgumentException("Ingredients must have positive, unique IDs.");
            }
        }
    }

    /**
     * Adds or renames an ingredient in the ingredient catalog.
     * If the ingredient ID is 0, the method adds a new ingredient with the highest existing ID plus 1.
     * Otherwise it renames the existing ingredient. On success, the method sets the saved ID and
     * trimmed name in {@code ingredient}.
     *
     * @param ingredient the ingredient to save
     * @throws IllegalArgumentException if the ingredient is not valid or not found
     * @throws IllegalStateException    if a database error occurs
     */
    public void saveIngredient(Ingredient ingredient) {
        if (ingredient == null || ingredient.getIngredientId() < 0) throw new IllegalArgumentException("Select a valid ingredient.");
        String name = Validation.text(ingredient.getIngredientName(), "Ingredient name", 80);
        int id = Database.transaction(conn -> {
            int ingredientId = ingredient.getIngredientId();
            if (ingredientId == 0) {
                try (PreparedStatement stmt = conn.prepareStatement("SELECT MAX(IngredientID) FROM Ingredient"); ResultSet rs = stmt.executeQuery()) {
                    rs.next(); ingredientId = Math.addExact(rs.getInt(1), 1);
                }
                try (PreparedStatement stmt = conn.prepareStatement("INSERT INTO Ingredient (IngredientName, IngredientID) VALUES (?, ?)")) {
                    stmt.setString(1, name); stmt.setInt(2, ingredientId); stmt.executeUpdate();
                }
            } else {
                try (PreparedStatement stmt = conn.prepareStatement("UPDATE Ingredient SET IngredientName=? WHERE IngredientID=?")) {
                    stmt.setString(1, name); stmt.setInt(2, ingredientId);
                    if (stmt.executeUpdate() != 1) throw new IllegalArgumentException("Ingredient not found. Reload the list.");
                }
            }
            return ingredientId;
        });
        ingredient.setIngredientId(id);
        ingredient.setIngredientName(name);
    }

    /**
     * Deletes an ingredient from the ingredient catalog.
     * The database refuses to delete an ingredient that a dish or an allergen uses.
     *
     * @param ingredientId ID of the ingredient
     * @return {@code true} if the ingredient was deleted; {@code false} if it was not found
     * @throws IllegalStateException if a database error occurs, for example when the ingredient is in use
     */
    public boolean deleteIngredient(int ingredientId) {
        Validation.positive(ingredientId, "Ingredient ID");
        return Database.transaction(conn -> {
            try (PreparedStatement stmt = conn.prepareStatement("DELETE FROM Ingredient WHERE IngredientID=?")) {
                stmt.setInt(1, ingredientId); return stmt.executeUpdate() == 1;
            }
        });
    }

    /**
     * Generates the allergen warnings for a saved dish.
     *
     * @param dishId ID of the dish
     * @return the allergens that the dish ingredients trigger
     */
    public ArrayList<Allergen> getAllergenWarningsForDish(int dishId) {
        return getAllergenWarnings(getIngredientsForDish(dishId));
    }

    /**
     * Generates the allergen warnings for a list of ingredients.
     * Each returned allergen contains only the given ingredients that trigger it.
     *
     * @param ingredients the ingredients to check
     * @return the triggered allergens, ordered by allergen name; empty if there are none
     * @throws IllegalArgumentException if {@code ingredients} is null
     */
    public ArrayList<Allergen> getAllergenWarnings(ArrayList<Ingredient> ingredients) {
        if (ingredients == null) throw new IllegalArgumentException("Supply an ingredient list.");
        if (ingredients.isEmpty()) return new ArrayList<>();
        String placeholders = String.join(",", java.util.Collections.nCopies(ingredients.size(), "?"));
        String sql = "SELECT a.AllergenCode, a.AllergenName, a.Description, a.CatalogID, i.IngredientID, i.IngredientName " +
                "FROM (Allergen a INNER JOIN IngredientAllergen ia ON a.AllergenCode=ia.AllergenCode) " +
                "INNER JOIN Ingredient i ON ia.IngredientID=i.IngredientID WHERE i.IngredientID IN (" + placeholders + ") ORDER BY a.AllergenName";
        try (Connection conn = Database.open(); PreparedStatement stmt = conn.prepareStatement(sql)) {
            for (int i = 0; i < ingredients.size(); i++) stmt.setInt(i + 1, ingredients.get(i).getIngredientId());
            return readAllergens(stmt);
        } catch (SQLException e) { throw readFailure(e); }
    }

    /**
     * Runs an allergen query and groups the rows by allergen code.
     * Each row gives one allergen and one (or no) triggering ingredient.
     *
     * @param stmt prepared query that returns allergen and ingredient columns
     * @return the allergens with their triggering ingredients, in query order
     * @throws SQLException if the query fails
     */
    static ArrayList<Allergen> readAllergens(PreparedStatement stmt) throws SQLException {
        Map<String, Allergen> allergens = new LinkedHashMap<>();
        try (ResultSet rs = stmt.executeQuery()) {
            while (rs.next()) {
                String code = rs.getString("AllergenCode");
                Allergen allergen = allergens.get(code);
                if (allergen == null) {
                    allergen = new Allergen(code, rs.getString("AllergenName"), rs.getString("Description"), rs.getInt("CatalogID"));
                    allergens.put(code, allergen);
                }
                int ingredientId = rs.getInt("IngredientID");
                if (!rs.wasNull()) allergen.getTriggeringIngredients().add(new Ingredient(ingredientId, rs.getString("IngredientName")));
            }
        }
        return new ArrayList<>(allergens.values());
    }

    /**
     * Wraps a read error in an exception with a message for the user.
     *
     * @param e the database error
     * @return the exception to throw
     */
    private IllegalStateException readFailure(SQLException e) {
        return new IllegalStateException("Cannot load database information. " + e.getMessage(), e);
    }
}
