package tindatrack.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

/**
 * Opens connections to TindaTrack's built-in H2 database (RTM Core).
 *
 * <p>H2 runs inside the app, so nothing has to be installed. All data is kept in one
 * file, {@code tindatrack.mv.db}, inside the data folder:</p>
 * <ul>
 *   <li>Installed app: {@code %LOCALAPPDATA%\TindaTrack\data} (set by {@link DesktopLauncher}).</li>
 *   <li>Running from code ({@code mvn javafx:run}): the project's {@code data} folder.</li>
 *   <li>Tests: a temporary folder (set through the {@code tindatrack.data.dir} property).</li>
 * </ul>
 * The folder and tables are created automatically the first time a connection is opened.
 */
public final class DatabaseConnection {

    /** System property that chooses the data folder. */
    public static final String DATA_DIR_PROPERTY = "tindatrack.data.dir";
    private static final Path DEFAULT_DATA_DIR = Path.of("data");
    private static final String DATABASE_NAME = "tindatrack";

    /**
     * MODE=MySQL keeps MySQL-style SQL working; IGNORECASE=TRUE makes text comparisons
     * ignore capital letters (as MySQL did); DB_CLOSE_DELAY=-1 keeps the database open
     * while the app runs instead of reopening the file for every query.
     */
    private static final String SETTINGS = ";MODE=MySQL;IGNORECASE=TRUE;DB_CLOSE_DELAY=-1";

    private static volatile boolean schemaReady;

    private DatabaseConnection() {
        // This utility class is used through its static getConnection method.
    }

    /**
     * Opens a new connection. The caller must close it, preferably using try-with-resources.
     * @throws IOException if the data folder cannot be created
     * @throws SQLException if the database cannot be opened (for example, TindaTrack is
     *                      already open in another window, which locks the file)
     */
    public static Connection getConnection() throws IOException, SQLException {
        Path folder = dataDirectory();
        Files.createDirectories(folder);
        String url = "jdbc:h2:file:" + folder.toAbsolutePath().resolve(DATABASE_NAME) + SETTINGS;
        Connection connection = DriverManager.getConnection(url, "tindatrack", "");
        if (!schemaReady) {
            prepareSchema(connection);
        }
        return connection;
    }

    /** Creates any missing tables once per app run. */
    private static synchronized void prepareSchema(Connection connection) throws IOException, SQLException {
        if (schemaReady) return;
        try {
            DatabaseSetup.createMissingTables(connection);
        } catch (IOException | SQLException | RuntimeException failure) {
            connection.close();
            throw failure;
        }
        schemaReady = true;
    }

    /** The folder holding the database file; see the class description. */
    public static Path dataDirectory() {
        String explicit = System.getProperty(DATA_DIR_PROPERTY);
        return explicit == null || explicit.isBlank() ? DEFAULT_DATA_DIR : Path.of(explicit);
    }

    /**
     * Forgets that the tables were checked, so the next connection checks again.
     * Only needed by tests that switch to a new, empty data folder.
     */
    public static synchronized void resetForNewDataDirectory() {
        schemaReady = false;
    }
}
