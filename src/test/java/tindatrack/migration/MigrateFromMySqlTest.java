package tindatrack.migration;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Map;

import org.junit.jupiter.api.Test;
import tindatrack.core.DatabaseSetup;

import static org.junit.jupiter.api.Assertions.*;

/** Uses two in-memory H2 databases: one stands in for the old MySQL data, one is the new database. */
class MigrateFromMySqlTest {

    @Test
    void copiesAllTablesKeepingIdsAndContinuesNumberingAfterThem() throws Exception {
        try (Connection oldDb = open("old_" + System.nanoTime());
             Connection newDb = open("new_" + System.nanoTime())) {
            DatabaseSetup.createMissingTables(oldDb);
            DatabaseSetup.createMissingTables(newDb);
            run(oldDb, "INSERT INTO users (user_id, full_name, username, password_hash) VALUES (3, 'Owner', 'owner', 'hash')");
            run(oldDb, "INSERT INTO products (product_id, name, price, stock_qty, expiration_date) VALUES "
                    + "(4, 'Rice', 56.00, 30, NULL), (11, 'Eggs', 9.00, 30, '2026-12-20')");
            run(oldDb, "INSERT INTO customers (customer_id, name, balance) VALUES (7, 'Juan', 80.00)");
            run(oldDb, "INSERT INTO credit_transactions (transaction_id, customer_id, items, amount, transaction_date) "
                    + "VALUES (20, 7, '2 Coke', 100.00, '2026-12-01 10:00:00')");
            run(oldDb, "INSERT INTO payments (payment_id, customer_id, amount, payment_date) VALUES (5, 7, 20.00, '2026-12-02 09:00:00')");

            Map<String, Integer> copied = MigrateFromMySql.copyAll(oldDb, newDb);

            assertEquals(Map.of("users", 1, "products", 2, "customers", 1, "credit_transactions", 1, "payments", 1), copied);
            assertEquals("Eggs", text(newDb, "SELECT name FROM products WHERE product_id = 11"));
            assertEquals(new BigDecimal("80.00"), number(newDb, "SELECT balance FROM customers WHERE customer_id = 7"));
            assertEquals("7", text(newDb, "SELECT customer_id FROM payments WHERE payment_id = 5"));

            run(newDb, "INSERT INTO products (name, price, stock_qty) VALUES ('New item', 1.00, 1)");
            assertEquals("12", text(newDb, "SELECT product_id FROM products WHERE name = 'New item'"));
        }
    }

    @Test
    void refusesToCopyIntoADatabaseThatAlreadyHasData() throws Exception {
        try (Connection oldDb = open("old_" + System.nanoTime());
             Connection newDb = open("new_" + System.nanoTime())) {
            DatabaseSetup.createMissingTables(oldDb);
            DatabaseSetup.createMissingTables(newDb);
            run(oldDb, "INSERT INTO products (name, price, stock_qty) VALUES ('Rice', 56.00, 30)");
            run(newDb, "INSERT INTO products (name, price, stock_qty) VALUES ('Already here', 1.00, 1)");

            assertThrows(IllegalStateException.class, () -> MigrateFromMySql.copyAll(oldDb, newDb));
            assertEquals("1", text(newDb, "SELECT COUNT(*) FROM products"));
        }
    }

    private static Connection open(String name) throws Exception {
        return DriverManager.getConnection("jdbc:h2:mem:" + name + ";MODE=MySQL;IGNORECASE=TRUE");
    }

    private static void run(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String text(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getString(1);
        }
    }

    private static BigDecimal number(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement(); ResultSet row = statement.executeQuery(sql)) {
            row.next();
            return row.getBigDecimal(1);
        }
    }
}
