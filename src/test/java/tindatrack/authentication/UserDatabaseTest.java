package tindatrack.authentication;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tindatrack.core.SessionState;
import tindatrack.testing.IsolatedDatabase;

import static org.junit.jupiter.api.Assertions.*;

/** Owner account rules on a temporary H2 database. */
class UserDatabaseTest {
    private UserDao users;

    @BeforeAll
    static void useTemporaryDatabase() throws Exception {
        IsolatedDatabase.verify();
    }

    @BeforeEach
    void emptyUsers() throws Exception {
        IsolatedDatabase.execute("DELETE FROM users");
        users = new UserDao(new SessionState());
    }

    @Test
    void onlyOneOwnerAccountCanBeCreated() throws Exception {
        assertFalse(users.hasOwner());
        assertEquals(UserDao.CreateResult.CREATED, users.createOwner("Maggie Dadivalos", "maggie", "hash"));
        assertTrue(users.hasOwner());
        assertEquals(UserDao.CreateResult.USERNAME_TAKEN, users.createOwner("Someone", "MAGGIE", "hash"));
        assertEquals(UserDao.CreateResult.OWNER_EXISTS, users.createOwner("Someone", "other", "hash"));
    }

    @Test
    void usernameLookupIgnoresCapitalLetters() throws Exception {
        users.createOwner("Maggie Dadivalos", "maggie", "hash");
        assertTrue(users.findByUsername("Maggie").isPresent());
    }
}
