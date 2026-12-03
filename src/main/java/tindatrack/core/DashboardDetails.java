package tindatrack.core;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Everything the redesigned dashboard shows besides the original three totals
 * (those stay in {@link DashboardSummary}).
 *
 * @param lowStockCount      products with stock at or below {@link DashboardDao#LOW_STOCK_LIMIT}
 * @param customersWithUtang customers whose balance is above zero
 * @param totalCustomers     every recorded customer
 * @param expiring           the nearest expired/expiring products (oldest date first)
 * @param lowStock           the products with the least stock (lowest first)
 * @param biggestBalances    customers who owe the most (highest first)
 * @param recentActivity     the latest utang and payments (newest first)
 */
public record DashboardDetails(long lowStockCount, long customersWithUtang, long totalCustomers,
                               List<ExpiringItem> expiring, List<StockItem> lowStock,
                               List<Balance> biggestBalances, List<Activity> recentActivity) {

    /** A product with an expiration date on or before the dashboard cutoff. */
    public record ExpiringItem(String name, LocalDate expirationDate) { }

    /** A product that is low on stock. */
    public record StockItem(String name, int stock) { }

    /** A customer and the amount they still owe. */
    public record Balance(String customerName, BigDecimal amount) { }

    /**
     * One utang or payment entry.
     * @param utang true for utang (credit purchase), false for a payment
     * @param items the items bought on credit; null for a payment
     */
    public record Activity(boolean utang, String customerName, String items,
                           BigDecimal amount, LocalDateTime time) { }
}
