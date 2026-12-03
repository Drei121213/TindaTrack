package tindatrack.core;

import java.nio.file.Path;
import tindatrack.TindaTrackApplication;

/** Entry point for the Windows image; Maven still starts TindaTrackApplication. */
public final class DesktopLauncher {
    private DesktopLauncher() { }

    public static void main(String[] args) {
        configure(System.getenv("LOCALAPPDATA"), System.getProperty("user.home"));
        TindaTrackApplication.main(args);
    }

    /** Selects user-owned settings without creating files or copying credentials. */
    static void configure(String localAppData, String userHome) {
        System.setProperty("tindatrack.packaged", "true");
        String explicit = System.getProperty("tindatrack.config.file");
        if (explicit == null || explicit.isBlank()) {
            Path base = localAppData == null || localAppData.isBlank()
                    ? Path.of(userHome, "AppData", "Local") : Path.of(localAppData);
            System.setProperty("tindatrack.config.file",
                    base.resolve("TindaTrack").resolve("config").resolve("database.properties").toString());
        }
    }
}
