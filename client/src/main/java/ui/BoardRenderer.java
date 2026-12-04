package ui;

import chess.ChessBoard;
import chess.ChessGame;
import chess.ChessPiece;
import chess.ChessPosition;

public class BoardRenderer {
    private static final String LIGHT_SQUARE = "\u001b[48;5;230m";
    private static final String DARK_SQUARE = "\u001b[48;5;137m";
    private static final String PIECE_TEXT = "\u001b[30m";
    private static final String RESET = "\u001b[0m";

    public static void draw(ChessBoard board, ChessGame.TeamColor perspective) {
        boolean white = perspective == ChessGame.TeamColor.WHITE;
        String labels = white ? "    a  b  c  d  e  f  g  h"
                : "    h  g  f  e  d  c  b  a";

        System.out.println(labels);

        for (int screenRow = 0; screenRow < 8; screenRow++) {
            int row = white ? 8 - screenRow : 1 + screenRow;
            System.out.print(row + "  ");

            for (int screenCol = 0; screenCol < 8; screenCol++) {
                int col = white ? 1 + screenCol : 8 - screenCol;
                String background = (row + col) % 2 == 1 ? LIGHT_SQUARE : DARK_SQUARE;
                ChessPiece piece = board.getPiece(new ChessPosition(row, col));

                System.out.print(background + PIECE_TEXT + " " + symbol(piece) + " " + RESET);
            }

            System.out.println("  " + row);
        }

        System.out.println(labels);
    }

    private static char symbol(ChessPiece piece) {
        if (piece == null) {
            return ' ';
        }

        char letter = switch (piece.getPieceType()) {
            case KING -> 'K';
            case QUEEN -> 'Q';
            case ROOK -> 'R';
            case BISHOP -> 'B';
            case KNIGHT -> 'N';
            case PAWN -> 'P';
        };

        return piece.getTeamColor() == ChessGame.TeamColor.WHITE
                ? letter : Character.toLowerCase(letter);
    }
}