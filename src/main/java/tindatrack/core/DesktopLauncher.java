package tindatrack.core;

import java.nio.file.Path;
import tindatrack.TindaTrackApplication;

/** Entry point for the installed Windows app; Maven still starts TindaTrackApplication. */
public final class DesktopLauncher {
    private DesktopLauncher() { }

    public static void main(String[] args) {
        configure(System.getenv("LOCALAPPDATA"), System.getProperty("user.home"));
        TindaTrackApplication.main(args);
    }

    /**
     * Stores the installed app's database in the current Windows user's
     * {@code %LOCALAPPDATA%\TindaTrack\data} folder (created on first launch),
     * unless {@code tindatrack.data.dir} was already set.
     */
    static void configure(String localAppData, String userHome) {
        System.setProperty("tindatrack.packaged", "true");
        String explicit = System.getProperty(DatabaseConnection.DATA_DIR_PROPERTY);
        if (explicit == null || explicit.isBlank()) {
            Path base = localAppData == null || localAppData.isBlank()
                    ? Path.of(userHome, "AppData", "Local") : Path.of(localAppData);
            System.setProperty(DatabaseConnection.DATA_DIR_PROPERTY,
                    base.resolve("TindaTrack").resolve("data").toString());
        }
    }
}
