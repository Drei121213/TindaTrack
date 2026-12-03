package tindatrack.core;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import tindatrack.authentication.OwnerSession;

/** Reads SB02 totals from existing tables; it never changes store records. */
public final class DashboardDao {
    /** A product with this many units or fewer counts as low stock. */
    public static final int LOW_STOCK_LIMIT = 5;
    /** Expired products plus those expiring within this many days are "expiring soon". */
    public static final int EXPIRING_DAYS = 7;
    /** How many rows each dashboard list shows. */
    public static final int LIST_SIZE = 5;

    private final SessionState sessions;
    private final OwnerSession owner;

    public DashboardDao(SessionState sessions, OwnerSession owner) {
        this.sessions = sessions;
        this.owner = owner;
    }

    public void requireOwnerAccess() {
        sessions.requireActive(owner);
    }

    /** One statement reads all totals together, avoiding joins that multiply rows. */
    public DashboardSummary readSummary(LocalDate today) throws IOException, SQLException {
        requireOwnerAccess();
        LocalDate cutoff = today.plusDays(7);
        String sql = """
                SELECT (SELECT COUNT(*) FROM products) AS total_products,
                       (SELECT COALESCE(SUM(balance), 0.00) FROM customers) AS total_credits,
                       (SELECT COUNT(*) FROM products
                        WHERE expiration_date IS NOT NULL AND expiration_date <= ?) AS expiring_products
                """;
        DashboardSummary summary;
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setObject(1, cutoff, java.sql.Types.DATE);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) throw new SQLException("The dashboard summary was not returned.");
                    summary = new DashboardSummary(row.getLong("total_products"), row.getBigDecimal("total_credits"),
                            row.getLong("expiring_products"), cutoff);
                }
            }
        }
        requireOwnerAccess();
        return summary;
    }

    /**
     * Reads the extra dashboard numbers and the four short lists. Read-only: it never
     * changes any record. All queries share one read-only connection.
     */
    public DashboardDetails readDetails(LocalDate today) throws IOException, SQLException {
        requireOwnerAccess();
        LocalDate cutoff = today.plusDays(EXPIRING_DAYS);
        DashboardDetails details;
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);

            long lowStockCount;
            long customersWithUtang;
            long totalCustomers;
            String countsSql = """
                    SELECT (SELECT COUNT(*) FROM products WHERE stock_qty <= ?) AS low_stock,
                           (SELECT COUNT(*) FROM customers WHERE balance > 0) AS owing,
                           (SELECT COUNT(*) FROM customers) AS customers
                    """;
            try (PreparedStatement statement = connection.prepareStatement(countsSql)) {
                statement.setInt(1, LOW_STOCK_LIMIT);
                try (ResultSet row = statement.executeQuery()) {
                    if (!row.next()) throw new SQLException("The dashboard counts were not returned.");
                    lowStockCount = row.getLong("low_stock");
                    customersWithUtang = row.getLong("owing");
                    totalCustomers = row.getLong("customers");
                }
            }

            List<DashboardDetails.ExpiringItem> expiring = new ArrayList<>();
            String expiringSql = """
                    SELECT name, expiration_date FROM products
                    WHERE expiration_date IS NOT NULL AND expiration_date <= ?
                    ORDER BY expiration_date, name LIMIT ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(expiringSql)) {
                statement.setObject(1, cutoff, java.sql.Types.DATE);
                statement.setInt(2, LIST_SIZE);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        expiring.add(new DashboardDetails.ExpiringItem(rows.getString("name"),
                                rows.getObject("expiration_date", LocalDate.class)));
                    }
                }
            }

            List<DashboardDetails.StockItem> lowStock = new ArrayList<>();
            String lowStockSql = """
                    SELECT name, stock_qty FROM products
                    WHERE stock_qty <= ? ORDER BY stock_qty, name LIMIT ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(lowStockSql)) {
                statement.setInt(1, LOW_STOCK_LIMIT);
                statement.setInt(2, LIST_SIZE);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        lowStock.add(new DashboardDetails.StockItem(rows.getString("name"), rows.getInt("stock_qty")));
                    }
                }
            }

            List<DashboardDetails.Balance> balances = new ArrayList<>();
            String balancesSql = """
                    SELECT name, balance FROM customers
                    WHERE balance > 0 ORDER BY balance DESC, name LIMIT ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(balancesSql)) {
                statement.setInt(1, LIST_SIZE);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        balances.add(new DashboardDetails.Balance(rows.getString("name"), rows.getBigDecimal("balance")));
                    }
                }
            }

            // Utang and payments are stored in two tables; UNION ALL merges them into one timeline.
            List<DashboardDetails.Activity> activity = new ArrayList<>();
            String activitySql = """
                    SELECT kind, customer_name, items, amount, happened FROM (
                        SELECT 'UTANG' AS kind, c.name AS customer_name, t.items AS items,
                               t.amount AS amount, t.transaction_date AS happened, t.transaction_id AS entry_id
                        FROM credit_transactions t JOIN customers c ON c.customer_id = t.customer_id
                        UNION ALL
                        SELECT 'PAID', c.name, NULL, p.amount, p.payment_date, p.payment_id
                        FROM payments p JOIN customers c ON c.customer_id = p.customer_id
                    ) AS entries
                    ORDER BY happened DESC, entry_id DESC LIMIT ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(activitySql)) {
                statement.setInt(1, LIST_SIZE);
                try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        activity.add(new DashboardDetails.Activity("UTANG".equals(rows.getString("kind")),
                                rows.getString("customer_name"), rows.getString("items"),
                                rows.getBigDecimal("amount"),
                                rows.getObject("happened", java.time.LocalDateTime.class)));
                    }
                }
            }

            details = new DashboardDetails(lowStockCount, customersWithUtang, totalCustomers,
                    List.copyOf(expiring), List.copyOf(lowStock), List.copyOf(balances), List.copyOf(activity));
        }
        requireOwnerAccess();
        return details;
    }
}
