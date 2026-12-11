package ui;

import chess.ChessGame;
import chess.ChessGame.TeamColor;
import chess.ChessMove;
import chess.ChessPiece.PieceType;
import chess.ChessPosition;
import client.ServerFacade;
import model.AuthData;
import model.GameData;
import websocket.messages.ServerMessage;

import java.io.IOException;
import java.net.ConnectException;
import java.net.http.HttpTimeoutException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.Set;

public class ChessClient {
    private final ServerFacade facade;
    private AuthData auth;
    private List<GameData> displayedGames = List.of();
    private volatile GameView gameView;

    private record GameView(int gameID, ChessGame game, TeamColor color) {}

    public ChessClient(int port) {
        facade = new ServerFacade(port);
    }

    public void run() {
        try {
            runConsole();
        } finally {
            try {
                facade.disconnectFromGame();
            } catch (IOException e) {
                System.out.println("Could not close the game connection.");
            }
        }
    }

    private void runConsole() {
        Scanner scanner = new Scanner(System.in);
        System.out.println("Welcome to Chess. Type help for commands.");

        while (true) {
            if (gameView != null) {
                System.out.print("[in game] >>> ");
            } else {
                System.out.print(auth == null ? "[signed out] >>> " : "[signed in] >>> ");
            }
            if (!scanner.hasNextLine()) {
                return;
            }

            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] words = line.split("\\s+");
            String command = words[0].toLowerCase(Locale.ROOT);

            if ((command.equals("help") || command.equals("quit")) && words.length != 1) {
                System.out.println("Usage: " + command);
                continue;
            }

            if (command.equals("quit")) {
                return;
            }

            try {
                GameView currentGame = gameView;
                if (auth == null) {
                    handleSignedOut(command, words);
                } else {
                    String arguments = line.substring(words[0].length()).trim();
                    if (currentGame != null) {
                        handleGameplay(command, arguments, currentGame, scanner);
                    } else {
                        handleSignedIn(command, arguments);
                    }
                }
            } catch (ConnectException e) {
                System.out.println("Could not connect to the chess server.");
            } catch (HttpTimeoutException e) {
                System.out.println("The chess server took too long to respond. Try again.");
            } catch (IOException e) {
                System.out.println(e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void handleSignedOut(String command, String[] words)
            throws IOException, InterruptedException {
        switch (command) {
            case "help" -> {
                System.out.println("register <username> <password> <email>");
                System.out.println("login <username> <password>");
                System.out.println("quit");
            }
            case "register" -> {
                if (words.length != 4) {
                    System.out.println("Usage: register <username> <password> <email>");
                    return;
                }

                auth = facade.register(words[1], words[2], words[3]);
                System.out.println("Signed in as " + auth.username() + ".");
            }
            case "login" -> {
                if (words.length != 3) {
                    System.out.println("Usage: login <username> <password>");
                    return;
                }

                auth = facade.login(words[1], words[2]);
                System.out.println("Signed in as " + auth.username() + ".");
            }
            default -> System.out.println("Unknown command. Type help.");
        }
    }

    private void handleSignedIn(String command, String arguments)
            throws IOException, InterruptedException {
        switch (command) {
            case "help" -> {
                System.out.println("create <game name>");
                System.out.println("list");
                System.out.println("play <game number> <white|black>");
                System.out.println("observe <game number>");
                System.out.println("logout");
                System.out.println("quit");
            }
            case "create" -> {
                if (arguments.isEmpty()) {
                    System.out.println("Usage: create <game name>");
                    return;
                }

                facade.createGame(auth.authToken(), arguments);
                System.out.println("Created game: " + arguments);
            }
            case "list" -> {
                if (!arguments.isEmpty()) {
                    System.out.println("Usage: list");
                    return;
                }

                listGames();
            }
            case "play" -> playGame(arguments);
            case "observe" -> observeGame(arguments);
            case "logout" -> {
                if (!arguments.isEmpty()) {
                    System.out.println("Usage: logout");
                    return;
                }

                facade.disconnectFromGame();
                facade.logout(auth.authToken());
                auth = null;
                displayedGames = List.of();
                System.out.println("Signed out.");
            }
            default -> System.out.println("Unknown command. Type help.");
        }
    }

    private void listGames() throws IOException, InterruptedException {
        displayedGames = facade.listGames(auth.authToken());

        if (displayedGames.isEmpty()) {
            System.out.println("No games yet. Type create <game name> to start one.");
            return;
        }

        for (int i = 0; i < displayedGames.size(); i++) {
            GameData game = displayedGames.get(i);
            String white = game.whiteUsername() == null ? "Open" : game.whiteUsername();
            String black = game.blackUsername() == null ? "Open" : game.blackUsername();

            System.out.printf("%d. %s | White: %s | Black: %s%n",
                    i + 1, game.gameName(), white, black);
        }
    }

    private void playGame(String arguments) throws IOException, InterruptedException {
        String[] words = arguments.split("\\s+");
        if (words.length != 2) {
            System.out.println("Usage: play <game number> <white|black>");
            return;
        }

        TeamColor color;
        switch (words[1].toLowerCase(Locale.ROOT)) {
            case "white" -> color = TeamColor.WHITE;
            case "black" -> color = TeamColor.BLACK;
            default -> {
                System.out.println("Choose white or black.");
                return;
            }
        }

        GameData game = findDisplayedGame(words[0]);
        if (game == null) {
            return;
        }

        facade.joinGame(auth.authToken(), game.gameID(), color.name());
        facade.connectToGame(auth.authToken(), game.gameID(),
                message -> handleGameMessage(message, game.gameID(), color));
        System.out.println("Joined " + game.gameName() + " as " + color + ".");
    }

    private void observeGame(String arguments) throws IOException {
        if (arguments.isEmpty() || arguments.split("\\s+").length != 1) {
            System.out.println("Usage: observe <game number>");
            return;
        }

        GameData game = findDisplayedGame(arguments);
        if (game == null) {
            return;
        }

        facade.connectToGame(auth.authToken(), game.gameID(),
                message -> handleGameMessage(message, game.gameID(), TeamColor.WHITE));
        System.out.println("Observing " + game.gameName() + ".");
    }

    private GameData findDisplayedGame(String selection) {
        if (displayedGames.isEmpty()) {
            System.out.println("Type list to see available game numbers.");
            return null;
        }

        try {
            int number = Integer.parseInt(selection);
            if (number >= 1 && number <= displayedGames.size()) {
                return displayedGames.get(number - 1);
            }
        } catch (NumberFormatException e) {
            System.out.println("Enter a game number from the list.");
            return null;
        }

        System.out.println("That game number is out of range. Type list to see your options.");
        return null;
    }

    private void handleGameMessage(ServerMessage message, int gameID, TeamColor color) {
        System.out.println();

        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                GameView updatedGame = new GameView(gameID, message.getGame(), color);
                gameView = updatedGame;
                BoardRenderer.draw(updatedGame.game().getBoard(), updatedGame.color());
            }
            case ERROR -> System.out.println(message.getErrorMessage());
            case NOTIFICATION -> System.out.println(message.getMessage());
        }
    }

    private void handleGameplay(String command, String arguments, GameView currentGame,
                                Scanner scanner) throws IOException {
        switch (command) {
            case "help" -> {
                System.out.println("help - Show gameplay commands");
                System.out.println("redraw - Show the current board");
                System.out.println("move <from> <to> [queen|rook|bishop|knight] - Make a move");
                System.out.println("highlight <square> - Highlight a piece's legal moves");
                System.out.println("leave - Leave the game and return to the signed-in menu");
                System.out.println("resign - Forfeit the game after confirming");
                System.out.println("quit - Exit the client");
            }
            case "redraw" -> {
                if (!arguments.isEmpty()) {
                    System.out.println("Usage: redraw");
                    return;
                }

                BoardRenderer.draw(currentGame.game().getBoard(), currentGame.color());
            }
            case "move" -> movePiece(arguments, currentGame.gameID());
            case "highlight" -> highlightMoves(arguments, currentGame);
            case "leave" -> leaveGame(arguments, currentGame.gameID());
            case "resign" -> resignGame(arguments, currentGame.gameID(), scanner);
            default -> System.out.println("Unknown gameplay command. Type help.");
        }
    }

    private void movePiece(String arguments, int gameID) throws IOException {
        String[] words = arguments.toLowerCase(Locale.ROOT).split("\\s+");
        if (words.length < 2 || words.length > 3 ||
                !words[0].matches("[a-h][1-8]") || !words[1].matches("[a-h][1-8]")) {
            System.out.println("Usage: move <from> <to> [queen|rook|bishop|knight]");
            return;
        }

        PieceType promotion = null;
        if (words.length == 3) {
            promotion = switch (words[2]) {
                case "q", "queen" -> PieceType.QUEEN;
                case "r", "rook" -> PieceType.ROOK;
                case "b", "bishop" -> PieceType.BISHOP;
                case "n", "knight" -> PieceType.KNIGHT;
                default -> null;
            };

            if (promotion == null) {
                System.out.println("Choose queen, rook, bishop, or knight for promotion.");
                return;
            }
        }

        ChessMove move = new ChessMove(parseSquare(words[0]), parseSquare(words[1]), promotion);
        facade.makeMove(auth.authToken(), gameID, move);
    }

    private void highlightMoves(String arguments, GameView currentGame) {
        String square = arguments.toLowerCase(Locale.ROOT);
        if (!square.matches("[a-h][1-8]")) {
            System.out.println("Usage: highlight <square>");
            return;
        }

        ChessPosition start = parseSquare(square);
        ChessGame game = currentGame.game();
        var moves = game.validMoves(start);
        if (moves == null) {
            System.out.println("There is no piece on " + square + ".");
            return;
        }

        Set<ChessPosition> highlightedSquares = new HashSet<>();
        highlightedSquares.add(start);
        for (ChessMove move : moves) {
            highlightedSquares.add(move.getEndPosition());
        }

        BoardRenderer.draw(game.getBoard(), currentGame.color(), highlightedSquares);
    }

    private void leaveGame(String arguments, int gameID) throws IOException {
        if (!arguments.isEmpty()) {
            System.out.println("Usage: leave");
            return;
        }

        facade.leaveGame(auth.authToken(), gameID);
        try {
            facade.disconnectFromGame();
        } finally {
            gameView = null;
        }
        System.out.println("Left the game.");
    }

    private void resignGame(String arguments, int gameID, Scanner scanner)
            throws IOException {
        if (!arguments.isEmpty()) {
            System.out.println("Usage: resign");
            return;
        }

        System.out.print("Resign this game? (y/n) ");
        if (!scanner.hasNextLine()) {
            return;
        }

        String answer = scanner.nextLine().trim();
        if (answer.equalsIgnoreCase("y") || answer.equalsIgnoreCase("yes")) {
            facade.resignGame(auth.authToken(), gameID);
        } else {
            System.out.println("Resignation canceled.");
        }
    }

    private ChessPosition parseSquare(String square) {
        int row = square.charAt(1) - '0';
        int column = square.charAt(0) - 'a' + 1;
        return new ChessPosition(row, column);
    }
}