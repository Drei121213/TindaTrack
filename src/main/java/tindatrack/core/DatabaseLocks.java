package tindatrack.core;

import java.sql.SQLException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Named locks that make "check, then insert" steps run one at a time, for example
 * checking that a product name is free and then adding it. (MySQL's GET_LOCK did this
 * before; H2 runs inside the app, so plain Java locks are enough.)
 *
 * <pre>
 * try (DatabaseLocks.Held lock = DatabaseLocks.acquire(DatabaseLocks.PRODUCT_NAMES);
 *      Connection connection = DatabaseConnection.getConnection()) {
 *     ... check and insert ...
 * } // the lock is released here
 * </pre>
 */
public final class DatabaseLocks {
    public static final String PRODUCT_NAMES = "product-names";
    public static final String CUSTOMER_NAMES = "customer-names";
    public static final String OWNER_REGISTRATION = "owner-registration";

    private static final Map<String, ReentrantLock> LOCKS = new ConcurrentHashMap<>();
    private static final long WAIT_SECONDS = 3;

    private DatabaseLocks() { }

    /** A lock being held; closing it releases the lock. */
    public interface Held extends AutoCloseable {
        @Override void close();
    }

    /**
     * Waits up to three seconds for the named lock.
     * @throws SQLException if another task kept the lock the whole time
     */
    public static Held acquire(String name) throws SQLException {
        ReentrantLock lock = LOCKS.computeIfAbsent(name, key -> new ReentrantLock());
        try {
            if (!lock.tryLock(WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw new SQLException("Another change is still being saved. Please try again.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new SQLException("The save was interrupted. Please try again.", interrupted);
        }
        return lock::unlock;
    }

    /** A placeholder for code paths that do not need a lock. */
    public static Held none() {
        return () -> { };
    }
}
