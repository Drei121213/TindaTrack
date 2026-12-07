package tindatrack.migration;

import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import tindatrack.core.DatabaseConnection;

/**
 * ONE-TIME TOOL: copies the old MySQL data into the new H2 database.
 *
 * <p>Run it with {@code scripts/migrate-from-mysql.ps1}. It reads the MySQL account from
 * {@code config/database.properties}, opens MySQL read-only, and copies all five tables
 * (keeping the same IDs, so utang and payments still belong to the right customers) into
 * the H2 database in the project's {@code data/} folder.</p>
 *
 * <p>Safety: it stops without changing anything if the H2 database already contains data,
 * and the whole copy is one transaction (all rows are saved, or none). MySQL is never
 * changed. Only row counts are printed, never names or amounts.</p>
 *
 * <p>This lives under src/test so it is not part of the installed app.</p>
 */
public final class MigrateFromMySql {

    /** Tables in copy order (customers before the tables that reference them) and their columns. */
    static final Map<String, List<String>> TABLES = new LinkedHashMap<>();
    static {
        TABLES.put("users", List.of("user_id", "full_name", "username", "password_hash", "created_at"));
        TABLES.put("products", List.of("product_id", "name", "price", "stock_qty", "expiration_date"));
        TABLES.put("customers", List.of("customer_id", "name", "balance"));
        TABLES.put("credit_transactions", List.of("transaction_id", "customer_id", "items", "amount", "transaction_date"));
        TABLES.put("payments", List.of("payment_id", "customer_id", "amount", "payment_date"));
    }

    private MigrateFromMySql() { }

    public static void main(String[] args) throws Exception {
        Path config = Path.of(args.length > 0 ? args[0] : "config/database.properties");
        Path dataDir = Path.of(args.length > 1 ? args[1] : "data");
        System.setProperty(DatabaseConnection.DATA_DIR_PROPERTY, dataDir.toString());

        System.out.println("Copying MySQL data into the H2 database in: " + dataDir.toAbsolutePath());
        try (Connection mysql = openMySql(config);
             Connection h2 = DatabaseConnection.getConnection()) {
            Map<String, Integer> copied = copyAll(mysql, h2);
            System.out.println();
            copied.forEach((table, rows) -> System.out.printf("  %-20s %d rows%n", table, rows));
            System.out.println("\nDone. Row counts in H2 match MySQL. Start TindaTrack with: mvn javafx:run");
        } catch (IllegalStateException refused) {
            System.out.println("\nNOTHING WAS COPIED: " + refused.getMessage());
            System.exit(1);
        }
    }

    /** Opens MySQL with the old settings file, read-only. */
    private static Connection openMySql(Path config) throws Exception {
        if (!Files.isRegularFile(config)) {
            throw new IllegalStateException("MySQL settings not found at " + config.toAbsolutePath());
        }
        Properties settings = new Properties();
        try (Reader reader = Files.newBufferedReader(config, StandardCharsets.UTF_8)) {
            settings.load(reader);
        }
        Properties login = new Properties();
        login.setProperty("user", settings.getProperty("db.username", "").trim());
        login.setProperty("password", settings.getProperty("db.password", ""));
        login.setProperty("connectTimeout", "5000");
        Connection connection = DriverManager.getConnection(settings.getProperty("db.url", "").trim(), login);
        connection.setReadOnly(true);
        return connection;
    }

    /**
     * Copies every table from source to target in one target transaction and checks the counts.
     * @return rows copied per table
     * @throws IllegalStateException if the target already has data or the counts do not match
     */
    static Map<String, Integer> copyAll(Connection source, Connection target) throws SQLException {
        for (String table : TABLES.keySet()) {
            if (count(target, table) > 0) {
                throw new IllegalStateException("the H2 database already has data in '" + table
                        + "'. Close TindaTrack, delete the project's data folder, and run this again.");
            }
        }
        Map<String, Integer> copied = new LinkedHashMap<>();
        target.setAutoCommit(false);
        try {
            for (Map.Entry<String, List<String>> table : TABLES.entrySet()) {
                copied.put(table.getKey(), copyTable(source, target, table.getKey(), table.getValue()));
            }
            for (String table : TABLES.keySet()) {
                int expected = count(source, table);
                if (count(target, table) != expected || copied.get(table) != expected) {
                    throw new IllegalStateException("row counts for '" + table + "' do not match.");
                }
            }
            target.commit();
        } catch (SQLException | RuntimeException failure) {
            target.rollback();
            throw failure;
        } finally {
            target.setAutoCommit(true);
        }
        return copied;
    }

    private static int copyTable(Connection source, Connection target, String table, List<String> columns)
            throws SQLException {
        String list = String.join(", ", columns);
        String idColumn = columns.getFirst();
        String select = "SELECT " + list + " FROM " + table + " ORDER BY " + idColumn;
        String insert = "INSERT INTO " + table + " (" + list + ") VALUES ("
                + String.join(", ", columns.stream().map(column -> "?").toList()) + ")";
        int rows = 0;
        int highestId = 0;
        try (Statement read = source.createStatement();
             ResultSet data = read.executeQuery(select);
             PreparedStatement write = target.prepareStatement(insert)) {
            while (data.next()) {
                for (int i = 1; i <= columns.size(); i++) {
                    write.setObject(i, data.getObject(i));
                }
                write.executeUpdate();
                highestId = Math.max(highestId, data.getInt(1));
                rows++;
            }
        }
        // New rows added later continue after the highest copied ID.
        try (Statement restart = target.createStatement()) {
            restart.execute("ALTER TABLE " + table + " ALTER COLUMN " + idColumn + " RESTART WITH " + (highestId + 1));
        }
        return rows;
    }

    private static int count(Connection connection, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            result.next();
            return result.getInt(1);
        }
    }
}
