package tindatrack.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Creates TindaTrack's five tables (RTM D.3) in a new database.
 * The statements come from {@code /tindatrack/database/schema.sql} inside the app and all
 * use {@code CREATE TABLE IF NOT EXISTS}, so existing tables and data are never changed.
 */
public final class DatabaseSetup {
    private static final String SCHEMA_RESOURCE = "/tindatrack/database/schema.sql";

    private DatabaseSetup() { }

    public static void createMissingTables(Connection connection) throws IOException, SQLException {
        try (Statement statement = connection.createStatement()) {
            for (String sql : schemaStatements()) {
                statement.execute(sql);
            }
        }
    }

    /** Splits schema.sql into statements, ignoring "--" comment lines. */
    static String[] schemaStatements() throws IOException {
        String text;
        try (InputStream in = DatabaseSetup.class.getResourceAsStream(SCHEMA_RESOURCE)) {
            if (in == null) throw new IOException("The database schema is missing from the app.");
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        StringBuilder withoutComments = new StringBuilder();
        for (String line : text.split("\\R")) {
            if (!line.strip().startsWith("--")) withoutComments.append(line).append('\n');
        }
        return java.util.Arrays.stream(withoutComments.toString().split(";"))
                .map(String::strip).filter(sql -> !sql.isEmpty()).toArray(String[]::new);
    }
}
