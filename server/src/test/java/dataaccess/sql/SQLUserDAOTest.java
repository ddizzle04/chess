package dataaccess.sql;

import dataaccess.DataAccessException;
import model.UserData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

import static org.junit.jupiter.api.Assertions.*;

public class SQLUserDAOTest {

    private SQLUserDAO userDAO;

    @BeforeEach
    void setup() throws DataAccessException {
        userDAO = new SQLUserDAO();
        userDAO.clear();
    }

    @Test
    void createUserPositive() throws DataAccessException {
        userDAO.createUser(new UserData(
                "testUser", "password", "test@email.com"));

        UserData user = userDAO.getUser("testUser");

        assertNotNull(user);
        assertEquals("testUser", user.username());
        assertEquals("test@email.com", user.email());
        assertTrue(BCrypt.checkpw("password", user.password()));
        assertNotEquals("password", user.password());
    }

    @Test
    void createUserNegative() throws DataAccessException {
        UserData user = new UserData(
                "testUser", "password", "test@email.com");

        userDAO.createUser(user);

        assertThrows(DataAccessException.class,
                () -> userDAO.createUser(user));
    }

    @Test
    void getUserPositive() throws DataAccessException {
        userDAO.createUser(new UserData(
                "testUser", "password", "test@email.com"));

        assertNotNull(userDAO.getUser("testUser"));
    }

    @Test
    void getUserNegative() throws DataAccessException {
        assertNull(userDAO.getUser("missingUser"));
    }

    @Test
    void clearPositive() throws DataAccessException {
        userDAO.createUser(new UserData(
                "testUser", "password", "test@email.com"));

        userDAO.clear();

        assertNull(userDAO.getUser("testUser"));
    }
}