package server;

import chess.ChessGame;
import chess.ChessGame.TeamColor;
import chess.ChessMove;
import chess.ChessPosition;
import chess.InvalidMoveException;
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
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ServerMessage;

import java.util.HashMap;
import java.util.Map;

public class WebSocketHandler {
    private final AuthDAO authDAO;
    private final GameDAO gameDAO;
    private final Gson gson;
    private final Map<Session, Connection> connections = new HashMap<>();

    private record Connection(int gameID, String authToken, WsMessageContext socket) {}

    public WebSocketHandler(AuthDAO authDAO, GameDAO gameDAO, Gson gson) {
        this.authDAO = authDAO;
        this.gameDAO = gameDAO;
        this.gson = gson;
    }

    public void onMessage(WsMessageContext ctx) {
        try {
            UserGameCommand command =
                    gson.fromJson(ctx.message(), UserGameCommand.class);

            if (command == null || command.getCommandType() == null) {
                send(ctx, ServerMessage.error("Missing command type"));
                return;
            }

            switch (command.getCommandType()) {
                case CONNECT -> connect(ctx, command);
                case MAKE_MOVE -> {
                    MakeMoveCommand moveCommand =
                            gson.fromJson(ctx.message(), MakeMoveCommand.class);
                    makeMove(ctx, moveCommand);
                }
                case LEAVE -> leave(ctx, command);
                case RESIGN -> resign(ctx, command);
            }
        } catch (JsonParseException e) {
            send(ctx, ServerMessage.error("Invalid JSON"));
        } catch (DataAccessException e) {
            send(ctx, ServerMessage.error("Could not access the game"));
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
        connections.put(ctx.session, new Connection(gameID, token, ctx));

        String username = auth.username();
        String role = "an observer";
        if (username.equals(game.whiteUsername())) {
            role = "White";
        } else if (username.equals(game.blackUsername())) {
            role = "Black";
        }

        ServerMessage notification =
                ServerMessage.notification(username + " connected as " + role);
        broadcast(gameID, notification, ctx.session);
    }

    private synchronized void makeMove(WsMessageContext ctx, MakeMoveCommand command)
            throws DataAccessException {
        Connection connection = connections.get(ctx.session);
        if (connection == null || command.getGameID() == null ||
                connection.gameID() != command.getGameID() ||
                !connection.authToken().equals(command.getAuthToken())) {
            send(ctx, ServerMessage.error("Connect to this game before making a move"));
            return;
        }

        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            send(ctx, ServerMessage.error("Invalid auth token"));
            return;
        }

        GameData game = gameDAO.getGame(connection.gameID());
        if (game == null) {
            send(ctx, ServerMessage.error("Game does not exist"));
            return;
        }

        ChessGame chessGame = game.game();
        if (chessGame.isGameOver()) {
            send(ctx, ServerMessage.error("The game is already over"));
            return;
        }

        String currentPlayer = chessGame.getTeamTurn() == TeamColor.WHITE
                ? game.whiteUsername()
                : game.blackUsername();
        if (!auth.username().equals(currentPlayer)) {
            send(ctx, ServerMessage.error("It is not your turn"));
            return;
        }

        ChessMove move = command.getMove();
        if (move == null || !isOnBoard(move.getStartPosition()) ||
                !isOnBoard(move.getEndPosition())) {
            send(ctx, ServerMessage.error("Invalid move coordinates"));
            return;
        }

        try {
            chessGame.makeMove(move);
        } catch (InvalidMoveException e) {
            send(ctx, ServerMessage.error("Illegal move"));
            return;
        }

        TeamColor nextTurn = chessGame.getTeamTurn();
        boolean inCheck = chessGame.isInCheck(nextTurn);
        boolean checkmate = inCheck && chessGame.isInCheckmate(nextTurn);
        boolean stalemate = !inCheck && chessGame.isInStalemate(nextTurn);

        if (checkmate || stalemate) {
            chessGame.endGame();
        }

        gameDAO.updateGame(game);
        broadcast(game.gameID(), ServerMessage.loadGame(chessGame), null);

        String from = squareName(move.getStartPosition());
        String to = squareName(move.getEndPosition());
        ServerMessage notification =
                ServerMessage.notification(auth.username() + " moved from " + from + " to " + to);
        broadcast(game.gameID(), notification, ctx.session);

        String nextPlayer = nextTurn == TeamColor.WHITE
                ? game.whiteUsername()
                : game.blackUsername();
        String player = nextPlayer == null ? nextTurn.toString() : nextPlayer;

        if (checkmate) {
            broadcast(game.gameID(),
                    ServerMessage.notification(player + " is in checkmate."), null);
        } else if (stalemate) {
            broadcast(game.gameID(),
                    ServerMessage.notification("Stalemate. The game is a draw."), null);
        } else if (inCheck) {
            broadcast(game.gameID(),
                    ServerMessage.notification(player + " is in check."), null);
        }
    }

    private synchronized void leave(WsMessageContext ctx, UserGameCommand command)
            throws DataAccessException {
        Connection connection = connections.get(ctx.session);
        if (connection == null || command.getGameID() == null ||
                connection.gameID() != command.getGameID() ||
                !connection.authToken().equals(command.getAuthToken())) {
            send(ctx, ServerMessage.error("Connect to this game before leaving"));
            return;
        }

        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            send(ctx, ServerMessage.error("Invalid auth token"));
            return;
        }

        GameData game = gameDAO.getGame(connection.gameID());
        if (game == null) {
            send(ctx, ServerMessage.error("Game does not exist"));
            return;
        }

        String username = auth.username();
        boolean leavingWhite = username.equals(game.whiteUsername());
        boolean leavingBlack = username.equals(game.blackUsername());

        if (leavingWhite || leavingBlack) {
            GameData updatedGame = new GameData(
                    game.gameID(),
                    leavingWhite ? null : game.whiteUsername(),
                    leavingBlack ? null : game.blackUsername(),
                    game.gameName(),
                    game.game()
            );
            gameDAO.updateGame(updatedGame);
        }

        connections.remove(ctx.session);
        broadcast(game.gameID(), ServerMessage.notification(username + " left the game"),
                ctx.session);
    }

    private synchronized void resign(WsMessageContext ctx, UserGameCommand command)
            throws DataAccessException {
        Connection connection = connections.get(ctx.session);
        if (connection == null || command.getGameID() == null ||
                connection.gameID() != command.getGameID() ||
                !connection.authToken().equals(command.getAuthToken())) {
            send(ctx, ServerMessage.error("Connect to this game before resigning"));
            return;
        }

        AuthData auth = authDAO.getAuth(command.getAuthToken());
        if (auth == null) {
            send(ctx, ServerMessage.error("Invalid auth token"));
            return;
        }

        GameData game = gameDAO.getGame(connection.gameID());
        if (game == null) {
            send(ctx, ServerMessage.error("Game does not exist"));
            return;
        }

        String username = auth.username();
        if (!username.equals(game.whiteUsername()) && !username.equals(game.blackUsername())) {
            send(ctx, ServerMessage.error("Only players can resign"));
            return;
        }

        ChessGame chessGame = game.game();
        if (chessGame.isGameOver()) {
            send(ctx, ServerMessage.error("The game is already over"));
            return;
        }

        chessGame.endGame();
        gameDAO.updateGame(game);
        broadcast(game.gameID(), ServerMessage.notification(username + " resigned"), null);
    }

    private void broadcast(int gameID, ServerMessage message, Session excludedSession) {
        for (Connection connection : connections.values()) {
            WsMessageContext socket = connection.socket();
            if (connection.gameID() == gameID &&
                    socket.session != excludedSession && socket.session.isOpen()) {
                send(socket, message);
            }
        }
    }

    private String squareName(ChessPosition position) {
        char file = (char) ('a' + position.getColumn() - 1);
        return Character.toString(file) + position.getRow();
    }

    private boolean isOnBoard(ChessPosition position) {
        return position != null &&
                position.getRow() >= 1 && position.getRow() <= 8 &&
                position.getColumn() >= 1 && position.getColumn() <= 8;
    }

    public synchronized void onClose(WsCloseContext ctx) {
        connections.remove(ctx.session);
    }

    private void send(WsMessageContext ctx, ServerMessage message) {
        ctx.send(gson.toJson(message));
    }
}