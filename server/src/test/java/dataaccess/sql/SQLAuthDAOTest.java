package dataaccess.sql;

import dataaccess.DataAccessException;
import model.AuthData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SQLAuthDAOTest {

    private SQLAuthDAO authDAO;

    @BeforeEach
    void setup() throws DataAccessException {
        authDAO = new SQLAuthDAO();
        authDAO.clear();
    }

    @Test
    void createAuthPositive() throws DataAccessException {
        AuthData auth = new AuthData("token123", "testUser");

        authDAO.createAuth(auth);

        assertEquals(auth, authDAO.getAuth("token123"));
    }

    @Test
    void createAuthNegative() throws DataAccessException {
        AuthData auth = new AuthData("token123", "testUser");

        authDAO.createAuth(auth);

        assertThrows(DataAccessException.class,
                () -> authDAO.createAuth(auth));
    }

    @Test
    void getAuthPositive() throws DataAccessException {
        authDAO.createAuth(new AuthData("token123", "testUser"));

        assertNotNull(authDAO.getAuth("token123"));
    }

    @Test
    void getAuthNegative() throws DataAccessException {
        assertNull(authDAO.getAuth("missingToken"));
    }

    @Test
    void deleteAuthPositive() throws DataAccessException {
        authDAO.createAuth(new AuthData("token123", "testUser"));

        authDAO.deleteAuth("token123");

        assertNull(authDAO.getAuth("token123"));
    }

    @Test
    void deleteAuthNegative() throws DataAccessException {
        assertDoesNotThrow(() -> authDAO.deleteAuth("missingToken"));
    }

    @Test
    void clearPositive() throws DataAccessException {
        authDAO.createAuth(new AuthData("token123", "testUser"));

        authDAO.clear();

        assertNull(authDAO.getAuth("token123"));
    }
}