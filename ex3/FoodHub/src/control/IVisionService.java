package control;

import Entity.Ingredient;
import java.util.ArrayList;

/**
 * Control interface to the external vision algorithm (for example YOLO or a VLM).
 * <p>
 * The vision algorithm generates the ingredient list of a dish from the dish image.
 * The assignment requires this interface to be modeled, but not implemented.
 * {@link MockVisionService} is a stand-in implementation.
 */
public interface IVisionService {
    /**
     * Detects the ingredients of a dish from its image.
     *
     * @param imagePath path of the dish image file
     * @return the detected ingredients; each one must exist in the ingredient catalog
     */
    ArrayList<Ingredient> detectIngredientsFromImage(String imagePath);
}