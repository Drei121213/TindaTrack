package tindatrack.testing;

import java.sql.Connection;
import java.sql.SQLException;
import org.h2.api.Trigger;

/** Test-only H2 trigger that makes every customer balance update fail. */
public class FailingTrigger implements Trigger {
    @Override
    public void fire(Connection connection, Object[] oldRow, Object[] newRow) throws SQLException {
        throw new SQLException("Injected balance update failure", "45000");
    }
}
