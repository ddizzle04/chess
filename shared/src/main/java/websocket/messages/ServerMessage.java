package websocket.messages;

import chess.ChessGame;

import java.util.Objects;

public class ServerMessage {
    ServerMessageType serverMessageType;
    private ChessGame game;
    private String errorMessage;
    private String message;

    public enum ServerMessageType {
        LOAD_GAME,
        ERROR,
        NOTIFICATION
    }

    public ServerMessage(ServerMessageType type) {
        this.serverMessageType = type;
    }

    public ServerMessageType getServerMessageType() {
        return this.serverMessageType;
    }

    public ChessGame getGame() {
        return game;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public String getMessage() {
        return message;
    }

    public static ServerMessage loadGame(ChessGame game) {
        ServerMessage response = new ServerMessage(ServerMessageType.LOAD_GAME);
        response.game = game;
        return response;
    }

    public static ServerMessage error(String errorMessage) {
        ServerMessage response = new ServerMessage(ServerMessageType.ERROR);
        response.errorMessage = "Error: " + errorMessage;
        return response;
    }

    public static ServerMessage notification(String message) {
        ServerMessage response = new ServerMessage(ServerMessageType.NOTIFICATION);
        response.message = message;
        return response;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ServerMessage that)) {
            return false;
        }
        return getServerMessageType() == that.getServerMessageType();
    }

    @Override
    public int hashCode() {
        return Objects.hash(getServerMessageType());
    }
}