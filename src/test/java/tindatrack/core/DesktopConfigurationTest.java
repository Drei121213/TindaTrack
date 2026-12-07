package tindatrack.core;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Checks where the database file is kept when running from code vs the installed app. */
class DesktopConfigurationTest {
    private String originalDataDir;
    private String originalPackaged;

    @BeforeEach
    void clearSettings() {
        originalDataDir = System.getProperty(DatabaseConnection.DATA_DIR_PROPERTY);
        originalPackaged = System.getProperty("tindatrack.packaged");
        System.clearProperty(DatabaseConnection.DATA_DIR_PROPERTY);
        System.clearProperty("tindatrack.packaged");
    }

    @AfterEach
    void restoreSettings() {
        restore(DatabaseConnection.DATA_DIR_PROPERTY, originalDataDir);
        restore("tindatrack.packaged", originalPackaged);
    }

    @Test
    void runningFromCodeUsesTheProjectDataFolder() {
        assertEquals(Path.of("data"), DatabaseConnection.dataDirectory());
        assertFalse(Boolean.getBoolean("tindatrack.packaged"));
    }

    @Test
    void installedAppUsesLocalAppData() {
        Path localData = Path.of("C:/Users/Example/AppData/Local");
        DesktopLauncher.configure(localData.toString(), "C:/Users/Example");
        assertTrue(Boolean.getBoolean("tindatrack.packaged"));
        assertEquals(localData.resolve("TindaTrack/data"), DatabaseConnection.dataDirectory());
    }

    @Test
    void installedAppFallsBackToUserHomeWithoutLocalAppData() {
        Path home = Path.of("C:/Users/Example");
        DesktopLauncher.configure("", home.toString());
        assertEquals(home.resolve("AppData/Local/TindaTrack/data"), DatabaseConnection.dataDirectory());
    }

    @Test
    void explicitDataFolderIsKept() {
        Path external = Path.of("D:/TindaTrackData");
        System.setProperty(DatabaseConnection.DATA_DIR_PROPERTY, external.toString());
        DesktopLauncher.configure("C:/Users/Example/AppData/Local", "C:/Users/Example");
        assertEquals(external, DatabaseConnection.dataDirectory());
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }
}
