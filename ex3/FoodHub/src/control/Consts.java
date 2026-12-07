package control;

import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URISyntaxException;

/**
 * Constants for the database connection.
 * <p>
 * The application uses the Microsoft Access file {@value #DB_NAME} through the UCanAccess JDBC driver.
 */
public final class Consts {
    /** Utility class: no instances. */
    private Consts() {}

    /** File name of the Microsoft Access database. */
    private static final String DB_NAME = "FoodHub.accdb";
    /** Absolute path of the database file. See {@link #getDBPath()} for the search order. */
    public static final String DB_FILE_PATH = getDBPath();
    /** JDBC connection string for UCanAccess. */
    public static final String CONN_STR = "jdbc:ucanaccess://" + DB_FILE_PATH + ";COLUMNORDER=DISPLAY";
    /** Maximum preparation time of a dish, in minutes from the submission of the order. */
    public static final int PREPARATION_LIMIT_MINUTES = 30;
    /** Maximum pause of a stall kitchen, in minutes. After this time, the unready dishes of the stall are canceled. */
    public static final int PAUSE_LIMIT_MINUTES = 10;
    /** Maximum quantity of one ordered dish. */
    public static final int MAX_QUANTITY = 20;
    /** Folder (next to the database) where the mock email and waiter services write their messages. */
    public static final String OUTBOX_FOLDER = "outbox";
    /** Folder (next to the database) for the QR code images of group orders. */
    public static final String QR_FOLDER = "qr";

    /**
     * Finds the database file. The search order is:
     * <ol>
     *   <li>the system property {@code foodhub.db.path}, if it is set;</li>
     *   <li>when the application runs from a JAR or EXE file: {@value #DB_NAME} in the same folder as that file;</li>
     *   <li>when the application runs from compiled classes (for example in Eclipse):
     *       {@code src/FoodHub.accdb} next to the classes folder, in the working folder, or in {@code FoodHub/src}.</li>
     * </ol>
     *
     * @return the absolute path of the database file
     * @throws IllegalStateException if the location of the application cannot be read
     */
    private static String getDBPath() {
        String configured = System.getProperty("foodhub.db.path");
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize().toString();
        }
        try {
            Path location = Path.of(Consts.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            if (Files.isRegularFile(location)) {
                return location.resolveSibling(DB_NAME).toString();
            }
            Path source = location.resolveSibling("src").resolve(DB_NAME);
            if (Files.isRegularFile(source)) return source.toString();
            if (Files.isRegularFile(Path.of("src", DB_NAME))) return Path.of("src", DB_NAME).toAbsolutePath().toString();
            if (Files.isRegularFile(Path.of("FoodHub", "src", DB_NAME))) return Path.of("FoodHub", "src", DB_NAME).toAbsolutePath().toString();
            return location.resolve(DB_NAME).toString();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Cannot locate the database.", e);
        }
    }

    /**
     * Gets a folder next to the database file.
     *
     * @param name folder name, for example {@link #OUTBOX_FOLDER}
     * @return the folder path (it can be missing)
     */
    public static Path dataFolder(String name) {
        return Path.of(DB_FILE_PATH).toAbsolutePath().resolveSibling(name);
    }
}
