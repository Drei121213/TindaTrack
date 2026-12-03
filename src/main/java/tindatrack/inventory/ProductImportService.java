package tindatrack.inventory;

import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import tindatrack.core.DatabaseConnection;
import tindatrack.inventory.ProductImportFile.Row;

/**
 * Imports products chosen in the Inventory screen.
 *
 * <ol>
 *   <li>{@link #preview} sorts the checked rows into "new" and "already in inventory".</li>
 *   <li>{@link #importNew} checks again and inserts only new names, all in one database
 *       transaction: either every new product is saved, or none are.</li>
 * </ol>
 * Existing products are never changed. Names are compared by the database, so the
 * comparison ignores capital letters (e.g. "lucky me" matches "Lucky Me").
 */
public final class ProductImportService {

    /** @param toAdd rows whose names are not in the inventory yet; toSkip rows that already exist */
    public record Preview(List<Row> toAdd, List<Row> toSkip) { }

    /** How many products were actually inserted and skipped. */
    public record Result(int added, int skipped) { }

    private static final String NAME_LOCK = "tindatrack.product-names"; // same lock as ProductDao.addProduct

    private final ProductDao products;

    public ProductImportService(ProductDao products) {
        this.products = products;
    }

    /** Read-only: finds which rows are new and which already exist. */
    public Preview preview(List<Row> rows) throws IOException, SQLException {
        products.requireOwnerAccess();
        List<Row> toAdd = new ArrayList<>();
        List<Row> toSkip = new ArrayList<>();
        try (Connection connection = DatabaseConnection.getConnection()) {
            connection.setReadOnly(true);
            for (Row row : rows) {
                (exists(connection, row.name()) ? toSkip : toAdd).add(row);
            }
        }
        products.requireOwnerAccess();
        return new Preview(List.copyOf(toAdd), List.copyOf(toSkip));
    }

    /**
     * Inserts every row whose name is not in the inventory, in one transaction.
     * Names are checked again here, so a product added after the preview is skipped.
     */
    public Result importNew(List<Row> rows) throws IOException, SQLException {
        products.requireOwnerAccess();
        try (Connection connection = DatabaseConnection.getConnection()) {
            lockProductNames(connection); // stops Add Product from inserting the same name meanwhile
            connection.setAutoCommit(false);
            try {
                int added = 0;
                String sql = "INSERT INTO products (name, price, stock_qty, expiration_date) VALUES (?, ?, ?, ?)";
                try (PreparedStatement insert = connection.prepareStatement(sql)) {
                    for (Row row : rows) {
                        if (exists(connection, row.name())) continue;
                        insert.setString(1, row.name());
                        insert.setBigDecimal(2, row.price());
                        insert.setInt(3, row.stock());
                        if (row.expiration() == null) insert.setNull(4, Types.DATE);
                        else insert.setDate(4, Date.valueOf(row.expiration()));
                        insert.executeUpdate();
                        added++;
                    }
                }
                products.requireOwnerAccess(); // do not save if the owner logged out meanwhile
                connection.commit();
                return new Result(added, rows.size() - added);
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    private static boolean exists(Connection connection, String name) throws SQLException {
        try (PreparedStatement check = connection.prepareStatement("SELECT 1 FROM products WHERE name = ? LIMIT 1")) {
            check.setString(1, name);
            try (ResultSet match = check.executeQuery()) {
                return match.next();
            }
        }
    }

    private static void lockProductNames(Connection connection) throws SQLException {
        // The lock is released automatically when the connection closes.
        try (PreparedStatement statement = connection.prepareStatement("SELECT GET_LOCK(?, 3)")) {
            statement.setString(1, NAME_LOCK);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || result.getInt(1) != 1) {
                    throw new SQLException("Another product change is in progress. Please try again.");
                }
            }
        }
    }
}
