package control;

import Entity.Ingredient;
import java.util.ArrayList;

/**
 * Stand-in implementation of {@link IVisionService}.
 * <p>
 * It does not analyse the image. It returns the first three ingredients of the
 * ingredient catalog, so that the "generate, then confirm or edit" flow can be tested.
 */
public class MockVisionService implements IVisionService {
    /** Creates the stand-in vision service. */
    public MockVisionService() {}

    /**
     * Returns up to three ingredients from the ingredient catalog.
     *
     * @param imagePath path of the dish image file (not used)
     * @return up to three ingredients from the catalog
     */
    @Override
    public ArrayList<Ingredient> detectIngredientsFromImage(String imagePath) {
        // Simulates a first detection: takes ingredients that are already in the system.
        ArrayList<Ingredient> allIngredients = DishControl.getInstance().getAllIngredients();
        ArrayList<Ingredient> detected = new ArrayList<>();
        
        for (int i = 0; i < Math.min(3, allIngredients.size()); i++) {
            detected.add(allIngredients.get(i));
        }
        return detected;
    }
}