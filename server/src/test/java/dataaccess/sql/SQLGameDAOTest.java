package dataaccess.sql;

import chess.ChessGame;
import dataaccess.DataAccessException;
import model.GameData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class SQLGameDAOTest {

    private SQLGameDAO gameDAO;

    @BeforeEach
    void setup() throws DataAccessException {
        gameDAO = new SQLGameDAO();
        gameDAO.clear();
    }

    @Test
    void createGamePositive() throws DataAccessException {
        int id = gameDAO.createGame(
                new GameData(0, null, null, "Test Game", new ChessGame()));

        assertTrue(id > 0);
        assertEquals("Test Game", gameDAO.getGame(id).gameName());
    }

    @Test
    void createGameNegative() {
        assertThrows(DataAccessException.class, () ->
                gameDAO.createGame(
                        new GameData(0, null, null, null, new ChessGame())));
    }

    @Test
    void getGamePositive() throws DataAccessException {
        int id = gameDAO.createGame(
                new GameData(0, null, null, "Test Game", new ChessGame()));

        GameData game = gameDAO.getGame(id);

        assertNotNull(game);
        assertEquals(id, game.gameID());
        assertEquals(new ChessGame(), game.game());
    }

    @Test
    void getGameNegative() throws DataAccessException {
        assertNull(gameDAO.getGame(999));
    }

    @Test
    void listGamesPositive() throws DataAccessException {
        gameDAO.createGame(
                new GameData(0, null, null, "Game One", new ChessGame()));

        gameDAO.createGame(
                new GameData(0, null, null, "Game Two", new ChessGame()));

        assertEquals(2, gameDAO.listGames().size());
    }

    @Test
    void listGamesEmpty() throws DataAccessException {
        assertTrue(gameDAO.listGames().isEmpty());
    }

    @Test
    void updateGamePositive() throws DataAccessException {
        int id = gameDAO.createGame(
                new GameData(0, null, null, "Test Game", new ChessGame()));

        gameDAO.updateGame(
                new GameData(id, "player1", null, "Test Game", new ChessGame()));

        assertEquals("player1", gameDAO.getGame(id).whiteUsername());
    }

    @Test
    void updateGameNegative() {
        assertThrows(DataAccessException.class, () ->
                gameDAO.updateGame(
                        new GameData(999, null, null, "Missing Game", new ChessGame())));
    }

    @Test
    void clearPositive() throws DataAccessException {
        gameDAO.createGame(
                new GameData(0, null, null, "Test Game", new ChessGame()));

        gameDAO.clear();

        assertTrue(gameDAO.listGames().isEmpty());
    }
}