package tindatrack.authentication;

import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.Optional;

import tindatrack.core.DatabaseConnection;
import tindatrack.core.DatabaseLocks;
import tindatrack.core.SessionState;

/** Reads and creates owner accounts in the TindaTrack database. */
public class UserDao {

    private final SessionState sessions;

    public UserDao(SessionState sessions) {
        this.sessions = sessions;
    }

    public enum CreateResult {
        CREATED, USERNAME_TAKEN, OWNER_EXISTS
    }

    /** The hash is needed only while checking credentials. */
    record LoginAccount(int userId, String fullName, String passwordHash) {
    }

    /**
     * Looks up login data only while signed out, binding the username as a SQL value.
     * @return the matching login record, or an empty result if no row exists
     */
    Optional<LoginAccount> findByUsername(String username) throws IOException, SQLException {
        sessions.requireSignedOut();
        String sql = "SELECT user_id, full_name, password_hash FROM users WHERE username = ?";
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, username);
            try (ResultSet row = statement.executeQuery()) {
                if (row.next()) {
                    return Optional.of(new LoginAccount(
                            row.getInt("user_id"), row.getString("full_name"),
                            row.getString("password_hash")));
                }
                return Optional.empty();
            }
        }
    }

    public boolean hasOwner() throws IOException, SQLException {
        sessions.requireSignedOut();
        try (Connection connection = DatabaseConnection.getConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM users LIMIT 1");
             ResultSet rows = statement.executeQuery()) {
            return rows.next();
        }
    }

    /**
     * Checks for an existing username or owner under a registration lock
     * before inserting an account. The lock is released when the connection closes.
     * @param passwordHash an already encoded password hash, never a plain password
     * @return CREATED, USERNAME_TAKEN, or OWNER_EXISTS according to the database checks
     */
    public CreateResult createOwner(String fullName, String username, String passwordHash)
            throws IOException, SQLException {
        sessions.requireSignedOut();
        // The registration lock is released when this block ends.
        try (DatabaseLocks.Held lock = DatabaseLocks.acquire(DatabaseLocks.OWNER_REGISTRATION);
             Connection connection = DatabaseConnection.getConnection()) {

            String checkSql = """
                    SELECT EXISTS(SELECT 1 FROM users WHERE username = ?) AS username_taken,
                           EXISTS(SELECT 1 FROM users) AS owner_exists
                    """;
            try (PreparedStatement check = connection.prepareStatement(checkSql)) {
                check.setString(1, username);
                try (ResultSet result = check.executeQuery()) {
                    result.next();
                    if (result.getBoolean("username_taken")) {
                        return CreateResult.USERNAME_TAKEN;
                    }
                    if (result.getBoolean("owner_exists")) {
                        return CreateResult.OWNER_EXISTS;
                    }
                }
            }

            String insertSql = "INSERT INTO users (full_name, username, password_hash) VALUES (?, ?, ?)";
            try (PreparedStatement insert = connection.prepareStatement(insertSql)) {
                insert.setString(1, fullName);
                insert.setString(2, username);
                insert.setString(3, passwordHash);
                insert.executeUpdate();
                return CreateResult.CREATED;
            } catch (SQLIntegrityConstraintViolationException exception) {
                if ("23505".equals(exception.getSQLState())) { // duplicate key (unique username)
                    return CreateResult.USERNAME_TAKEN;
                }
                throw exception;
            }
        }
    }
}
