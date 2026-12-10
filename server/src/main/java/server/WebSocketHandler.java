package server;

import com.google.gson.Gson;
import com.google.gson.JsonParseException;
import dataaccess.AuthDAO;
import dataaccess.DataAccessException;
import dataaccess.GameDAO;
import io.javalin.websocket.WsCloseContext;
import io.javalin.websocket.WsMessageContext;
import model.AuthData;
import model.GameData;
import org.eclipse.jetty.websocket.api.Session;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.util.HashMap;
import java.util.Map;

public class WebSocketHandler {
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final Gson gson;
    private final Map<Session, Connection> connections = new HashMap<>();

    private record Connection(int gameID, WsMessageContext socket) {}

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO, Gson gson) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
        this.gson = gson;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command =
                    gson.fromJson(ctx.message(), UserGameCommand.class);

            if (command == null ||
                    command.getCommandType() != UserGameCommand.CommandType.CONNECT) {
                send(ctx, ServerMessage.error("Expected a CONNECT command"));
                return;
            }

            connect(ctx, command);
        } catch (JsonParseException e) {
            send(ctx, ServerMessage.error("Invalid JSON"));
        } catch (DataAccessException e) {
            send(ctx, ServerMessage.error("Could not load the game"));
        }
    }

    private synchronized void connect(WsMessageContext ctx, UserGameCommand command)
            throws DataAccessException {
        String token = command.getAuthToken();
        AuthData auth = token == null ? null : authDAO.getAuth(token);
        if (auth == null) {
            send(ctx, ServerMessage.error("Invalid auth token"));
            return;
        }

        Integer gameID = command.getGameID();
        GameData game = gameID == null ? null : gameDAO.getGame(gameID);
        if (game == null) {
            send(ctx, ServerMessage.error("Game does not exist"));
            return;
        }

        send(ctx, ServerMessage.loadGame(game.game()));
        connections.put(ctx.session, new Connection(gameID, ctx));

        String username = auth.username();
        String role = "an observer";
        if (username.equals(game.whiteUsername())) {
            role = "White";
        } else if (username.equals(game.blackUsername())) {
            role = "Black";
        }

        ServerMessage notification =
                ServerMessage.notification(username + " connected as " + role);
        for (Connection connection : connections.values()) {
            WsMessageContext other = connection.socket();
            if (connection.gameID() == gameID &&
                    other.session != ctx.session && other.session.isOpen()) {
                send(other, notification);
            }
        }
    }

    public synchronized void onClose(WsCloseContext ctx) {
        connections.remove(ctx.session);
    }

    private void send(WsMessageContext ctx, ServerMessage message) {
        ctx.send(gson.toJson(message));
    }
}