package client;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import server.Server;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;

class ServerFacadeTests {
    private static Server server;
    private static ServerFacade facade;
    private static int port;

    @BeforeAll
    static void startServer() {
        server = new Server();
        port = server.run(0);
        facade = new ServerFacade(port);
    }

    @AfterAll
    static void stopServer() {
        server.stop();
    }

    @BeforeEach
    void clearDatabase() throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/db"))
                .timeout(Duration.ofSeconds(5))
                .DELETE()
                .build();

        var response = HttpClient.newHttpClient()
                .send(request, HttpResponse.BodyHandlers.discarding());

        assertEquals(200, response.statusCode());
    }

    @Test
    void registerSucceeds() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");

        assertEquals("player1", auth.username());
        assertNotNull(auth.authToken());
        assertFalse(auth.authToken().isBlank());
    }

    @Test
    void registerRejectsDuplicateUsername() throws Exception {
        facade.register("player1", "password", "p1@email.com");

        var error = assertThrows(IOException.class,
                () -> facade.register("player1", "password", "other@email.com"));

        assertEquals("That username is already taken.", error.getMessage());
    }

    @Test
    void loginSucceeds() throws Exception {
        facade.register("player1", "password", "p1@email.com");

        var auth = facade.login("player1", "password");

        assertEquals("player1", auth.username());
        assertNotNull(auth.authToken());
        assertFalse(auth.authToken().isBlank());
    }

    @Test
    void loginRejectsWrongPassword() throws Exception {
        facade.register("player1", "password", "p1@email.com");

        var error = assertThrows(IOException.class,
                () -> facade.login("player1", "wrong-password"));

        assertEquals("Incorrect username or password.", error.getMessage());
    }

    @Test
    void logoutInvalidatesToken() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");
        var token = auth.authToken();

        facade.logout(token);

        var error = assertThrows(IOException.class, () -> facade.logout(token));
        assertEquals("Your session is no longer valid.", error.getMessage());
    }

    @Test
    void logoutRejectsUnknownToken() {
        var error = assertThrows(IOException.class, () -> facade.logout("unknown-token"));

        assertEquals("Your session is no longer valid.", error.getMessage());
    }

    @Test
    void createGameReturnsAnID() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");

        int gameID = facade.createGame(auth.authToken(), "Friday Chess");

        assertTrue(gameID > 0);
    }

    @Test
    void createGameRejectsUnknownToken() {
        var error = assertThrows(IOException.class,
                () -> facade.createGame("unknown-token", "Friday Chess"));

        assertEquals("Your session is no longer valid.", error.getMessage());
    }

    @Test
    void listGamesReturnsTheCreatedGame() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");
        int gameID = facade.createGame(auth.authToken(), "Friday Chess");

        var games = facade.listGames(auth.authToken());

        assertEquals(1, games.size());
        assertEquals(gameID, games.get(0).gameID());
        assertEquals("Friday Chess", games.get(0).gameName());
    }

    @Test
    void listGamesRejectsUnknownToken() {
        var error = assertThrows(IOException.class,
                () -> facade.listGames("unknown-token"));

        assertEquals("Your session is no longer valid.", error.getMessage());
    }

    @Test
    void joinGameAssignsTheChosenColor() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");
        int gameID = facade.createGame(auth.authToken(), "Friday Chess");

        facade.joinGame(auth.authToken(), gameID, "WHITE");

        var game = facade.listGames(auth.authToken()).get(0);
        assertEquals("player1", game.whiteUsername());
        assertNull(game.blackUsername());
    }

    @Test
    void joinGameRejectsAnOccupiedColor() throws Exception {
        var first = facade.register("player1", "password", "p1@email.com");
        var second = facade.register("player2", "password", "p2@email.com");
        int gameID = facade.createGame(first.authToken(), "Friday Chess");
        facade.joinGame(first.authToken(), gameID, "WHITE");

        var error = assertThrows(IOException.class,
                () -> facade.joinGame(second.authToken(), gameID, "WHITE"));

        assertEquals("That color is already taken.", error.getMessage());
    }

    @Test
    void joinGameRejectsUnknownToken() throws Exception {
        var auth = facade.register("player1", "password", "p1@email.com");
        int gameID = facade.createGame(auth.authToken(), "Friday Chess");

        var error = assertThrows(IOException.class,
                () -> facade.joinGame("unknown-token", gameID, "WHITE"));

        assertEquals("Your session is no longer valid.", error.getMessage());
    }
}