package client;

import chess.ChessMove;
import com.google.gson.Gson;
import jakarta.websocket.DeploymentException;
import model.AuthData;
import model.GameData;
import model.UserData;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.function.Consumer;

public class ServerFacade {
    private final String serverUrl;
    private final URI gameSocketUri;
    private WebSocketCommunicator gameSocket;
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final Gson gson = new Gson();

    public ServerFacade(int port) {
        serverUrl = "http://localhost:" + port;
        gameSocketUri = URI.create("ws://localhost:" + port + "/ws");
    }

    public void connectToGame(String authToken, int gameID,
                              Consumer<ServerMessage> messageHandler) throws IOException {
        disconnectFromGame();

        try {
            gameSocket = new WebSocketCommunicator(gameSocketUri, messageHandler);
        } catch (DeploymentException e) {
            throw new IOException("Could not open the game connection.", e);
        }

        try {
            gameSocket.send(new UserGameCommand(
                    UserGameCommand.CommandType.CONNECT, authToken, gameID));
        } catch (IOException e) {
            try {
                disconnectFromGame();
            } catch (IOException closeError) {
                e.addSuppressed(closeError);
            }
            throw new IOException("Could not send the game connection request.", e);
        }
    }

    public void disconnectFromGame() throws IOException {
        if (gameSocket != null) {
            WebSocketCommunicator socket = gameSocket;
            gameSocket = null;
            socket.close();
        }
    }

    public void makeMove(String authToken, int gameID, ChessMove move) throws IOException {
        sendGameCommand(new MakeMoveCommand(authToken, gameID, move));
    }

    public void leaveGame(String authToken, int gameID) throws IOException {
        sendGameCommand(new UserGameCommand(
                UserGameCommand.CommandType.LEAVE, authToken, gameID));
    }

    public void resignGame(String authToken, int gameID) throws IOException {
        sendGameCommand(new UserGameCommand(
                UserGameCommand.CommandType.RESIGN, authToken, gameID));
    }

    private void sendGameCommand(UserGameCommand command) throws IOException {
        if (gameSocket == null) {
            throw new IOException("Connect to a game first.");
        }

        gameSocket.send(command);
    }

    public AuthData register(String username, String password, String email)
            throws IOException, InterruptedException {
        var response = postUser("/user", new UserData(username, password, email));

        if (response.statusCode() == 403) {
            throw new IOException("That username is already taken.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Registration failed. Check your information and try again.");
        }

        return gson.fromJson(response.body(), AuthData.class);
    }

    public AuthData login(String username, String password)
            throws IOException, InterruptedException {
        var response = postUser("/session", new UserData(username, password, null));

        if (response.statusCode() == 401) {
            throw new IOException("Incorrect username or password.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Login failed. Try again.");
        }

        return gson.fromJson(response.body(), AuthData.class);
    }

    public void logout(String authToken) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(serverUrl + "/session"))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", authToken)
                .DELETE()
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());

        if (response.statusCode() == 401) {
            throw new IOException("Your session is no longer valid.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Logout failed. Try again.");
        }
    }

    public int createGame(String authToken, String gameName)
            throws IOException, InterruptedException {
        var body = new CreateGameRequest(gameName);
        var request = HttpRequest.newBuilder(URI.create(serverUrl + "/game"))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", authToken)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 401) {
            throw new IOException("Your session is no longer valid.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Could not create the game. Check the game name and try again.");
        }

        return gson.fromJson(response.body(), CreateGameResponse.class).gameID();
    }

    public List<GameData> listGames(String authToken)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(serverUrl + "/game"))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", authToken)
                .GET()
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 401) {
            throw new IOException("Your session is no longer valid.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Could not list games. Try again.");
        }

        return gson.fromJson(response.body(), ListGamesResponse.class).games();
    }

    public void joinGame(String authToken, int gameID, String playerColor)
            throws IOException, InterruptedException {
        var body = new JoinGameRequest(gameID, playerColor);
        var request = HttpRequest.newBuilder(URI.create(serverUrl + "/game"))
                .timeout(Duration.ofSeconds(5))
                .header("Authorization", authToken)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(gson.toJson(body)))
                .build();

        var response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());

        if (response.statusCode() == 401) {
            throw new IOException("Your session is no longer valid.");
        }
        if (response.statusCode() == 403) {
            throw new IOException("That color is already taken.");
        }
        if (response.statusCode() != 200) {
            throw new IOException("Could not join the game. Check the game and color.");
        }
    }

    private record JoinGameRequest(int gameID, String playerColor) {}

    private record ListGamesResponse(List<GameData> games) {}

    private record CreateGameRequest(String gameName) {}

    private record CreateGameResponse(int gameID) {}

    private HttpResponse<String> postUser(String path, UserData user)
            throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(serverUrl + path))
                .timeout(Duration.ofSeconds(5))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(gson.toJson(user)))
                .build();

        return httpClient.send(request, HttpResponse.BodyHandlers.ofString());
    }
}