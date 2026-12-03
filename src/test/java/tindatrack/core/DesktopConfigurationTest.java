package tindatrack.core;

import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** Checks that packaging cannot accidentally select the development credentials. */
class DesktopConfigurationTest {
    private String originalPath;
    private String originalPackaged;

    @BeforeEach
    void saveProperties() {
        originalPath = System.getProperty("tindatrack.config.file");
        originalPackaged = System.getProperty("tindatrack.packaged");
        System.clearProperty("tindatrack.config.file");
        System.clearProperty("tindatrack.packaged");
    }

    @AfterEach
    void restoreProperties() {
        restore("tindatrack.config.file", originalPath);
        restore("tindatrack.packaged", originalPackaged);
    }

    @Test
    void developmentKeepsItsExistingConfiguration() {
        assertEquals(Path.of("config", "database.properties"), DatabaseConnection.configurationPath());
        assertFalse(Boolean.getBoolean("tindatrack.packaged"));
    }

    @Test
    void packagedLaunchSelectsUserSettingsInsteadOfDevelopmentSettings() {
        Path localData = Path.of("C:/Example User/Local Data");
        DesktopLauncher.configure(localData.toString(), "C:/Example User");
        assertTrue(Boolean.getBoolean("tindatrack.packaged"));
        assertEquals(localData.resolve("TindaTrack/config/database.properties"), DatabaseConnection.configurationPath());
        assertNotEquals(Path.of("config/database.properties"), DatabaseConnection.configurationPath());
    }

    @Test
    void explicitExternalConfigurationIsPreserved() {
        Path external = Path.of("C:/Portable Test/settings.properties");
        System.setProperty("tindatrack.config.file", external.toString());
        DesktopLauncher.configure("C:/Local Data", "C:/Example User");
        assertEquals(external, DatabaseConnection.configurationPath());
    }

    @Test
    void missingLocalAppDataUsesTheCurrentUserHome() {
        Path home = Path.of("C:/Example User");
        DesktopLauncher.configure(null, home.toString());
        assertEquals(home.resolve("AppData/Local/TindaTrack/config/database.properties"), DatabaseConnection.configurationPath());
    }

    private static void restore(String key, String value) {
        if (value == null) System.clearProperty(key);
        else System.setProperty(key, value);
    }
}
