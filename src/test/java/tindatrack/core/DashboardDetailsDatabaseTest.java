package tindatrack.core;

import java.math.BigDecimal;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tindatrack.authentication.OwnerSession;
import tindatrack.testing.IsolatedDatabase;

import static org.junit.jupiter.api.Assertions.*;

/** The dashboard's four lists and extra counts, on a temporary H2 database. */
class DashboardDetailsDatabaseTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private DashboardDao dashboard;

    @BeforeAll
    static void useTemporaryDatabase() throws Exception {
        IsolatedDatabase.verify();
    }

    @BeforeEach
    void fixtures() throws Exception {
        IsolatedDatabase.execute("DELETE FROM payments");
        IsolatedDatabase.execute("DELETE FROM credit_transactions");
        IsolatedDatabase.execute("DELETE FROM customers");
        IsolatedDatabase.execute("DELETE FROM products");
        IsolatedDatabase.execute("""
                INSERT INTO products (name, price, stock_qty, expiration_date) VALUES
                ('Expired bread', 3, 10, '2026-12-01'),
                ('Crackers', 45, 3, '2026-12-06'),
                ('Eggs', 9, 0, '2026-12-25'),
                ('Rice', 56, 40, NULL),
                ('Soap', 28, 5, NULL)
                """);
        IsolatedDatabase.execute("""
                INSERT INTO customers (name, balance) VALUES
                ('Juan Reyes', 820.00), ('Ana Santos', 100.00), ('Paid Up', 0.00)
                """);
        IsolatedDatabase.execute("""
                INSERT INTO credit_transactions (customer_id, items, amount, transaction_date)
                SELECT customer_id, '2 Coke', 40.00, '2026-12-03 13:20:00' FROM customers WHERE name = 'Juan Reyes'
                """);
        IsolatedDatabase.execute("""
                INSERT INTO payments (customer_id, amount, payment_date)
                SELECT customer_id, 200.00, '2026-12-03 11:05:00' FROM customers WHERE name = 'Ana Santos'
                """);
        SessionState sessions = new SessionState();
        OwnerSession owner = new OwnerSession(1, "Dashboard test owner");
        sessions.begin(owner);
        dashboard = new DashboardDao(sessions, owner);
    }

    @Test
    void readsCountsAndListsInTheRightOrder() throws Exception {
        DashboardDetails details = dashboard.readDetails(TODAY);
        assertEquals(3, details.lowStockCount());
        assertEquals(2, details.customersWithUtang());
        assertEquals(3, details.totalCustomers());

        assertEquals(java.util.List.of("Expired bread", "Crackers"),
                details.expiring().stream().map(DashboardDetails.ExpiringItem::name).toList());
        assertEquals(java.util.List.of("Eggs", "Crackers", "Soap"),
                details.lowStock().stream().map(DashboardDetails.StockItem::name).toList());
        assertEquals("Juan Reyes", details.biggestBalances().getFirst().customerName());
        assertEquals(2, details.biggestBalances().size(), "fully paid customers are not listed");

        DashboardDetails.Activity newest = details.recentActivity().getFirst();
        assertTrue(newest.utang());
        assertEquals("2 Coke", newest.items());
        DashboardDetails.Activity payment = details.recentActivity().get(1);
        assertFalse(payment.utang());
        assertNull(payment.items());
        assertEquals(new BigDecimal("200.00"), payment.amount());
    }
}
