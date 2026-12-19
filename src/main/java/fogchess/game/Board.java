package fogchess.game;

import java.util.ArrayList;
import java.util.List;

/** Mutable 10-by-10 piece grid used for private and rendered game views. */
public final class Board {
    public static final int SIZE = 10;
    private final Piece[][] squares;

    /** Creates an empty board. */
    public Board() {
        squares = new Piece[SIZE][SIZE];
    }

    /** Creates a board view backed by the supplied square array. */
    private Board(Piece[][] squares) {
        this.squares = squares;
    }

    /** Builds the public initial position containing all four players' pieces. */
    public static Board initialPosition() {
        Board board = new Board();
        PieceType[] backRank = {PieceType.ROOK, PieceType.KING, PieceType.QUEEN, PieceType.ROOK};
        for (int player = 1; player <= 4; player++) {
            for (int offset = 0; offset < backRank.length; offset++) {
                int linePosition = 3 + offset;
                int backRow;
                int backCol;
                int pawnRow;
                int pawnCol;
                switch (player) {
                    case 1 -> {
                        backRow = 9; backCol = linePosition;
                        pawnRow = 8; pawnCol = linePosition;
                    }
                    case 2 -> {
                        backRow = linePosition; backCol = 0;
                        pawnRow = linePosition; pawnCol = 1;
                    }
                    case 3 -> {
                        backRow = 0; backCol = linePosition;
                        pawnRow = 1; pawnCol = linePosition;
                    }
                    case 4 -> {
                        backRow = linePosition; backCol = 9;
                        pawnRow = linePosition; pawnCol = 8;
                    }
                    default -> throw new IllegalStateException("There are exactly four players.");
                }
                String id = backRank[offset].idPrefix + (backRank[offset] == PieceType.ROOK ? (offset == 0 ? "1" : "2") : "");
                board.squares[backRow][backCol] = createPiece(backRank[offset], player, "P" + player + "-" + id);
                board.squares[pawnRow][pawnCol] = new Pawn(player, "P" + player + "-P" + (offset + 1));
            }
        }
        return board;
    }

    /** Builds the private starting board containing only one player's pieces. */
    public static Board initialPositionFor(int player) {
        if (player < 1 || player > 4) {
            throw new IllegalArgumentException("There are exactly four players.");
        }
        Board complete = initialPosition();
        Board privateBoard = new Board();
        for (LocatedPiece located : complete.piecesFor(player)) {
            privateBoard.placePiece(located.row(), located.col(), located.piece());
        }
        return privateBoard;
    }

    /** Creates a piece instance for one of the configured back-rank types. */
    private static Piece createPiece(PieceType type, int player, String id) {
        return switch (type) {
            case ROOK -> new Rook(player, id);
            case KING -> new King(player, id);
            case QUEEN -> new Queen(player, id);
        };
    }

    /** Recreates a visible piece from its public owner, ID, and display initial. */
    public static Piece pieceFromDescriptor(int player, String id, char initial) {
        return switch (initial) {
            case 'P' -> new Pawn(player, id);
            case 'R' -> new Rook(player, id);
            case 'K' -> new King(player, id);
            case 'Q' -> new Queen(player, id);
            case 'B' -> new Bishop(player, id);
            case 'N' -> new Knight(player, id);
            default -> throw new IllegalArgumentException("Unknown piece initial: " + initial);
        };
    }

    /** Places a piece on an empty in-bounds square. */
    public void placePiece(int row, int col, Piece piece) {
        if (!inBounds(row, col) || piece == null || squares[row][col] != null) {
            throw new IllegalArgumentException("Cannot place a piece on this square.");
        }
        squares[row][col] = piece;
    }

    /** Returns the piece at a square, or {@code null} when it is empty or out of bounds. */
    public Piece pieceAt(int row, int col) {
        return inBounds(row, col) ? squares[row][col] : null;
    }

    /** Makes a legal move and returns the captured piece, if any. */
    public Piece moveAndReturnCapture(int fromRow, int fromCol, int toRow, int toCol) {
        Piece moving = pieceAt(fromRow, fromCol);
        if (moving == null || !moving.isLegalMove(this, fromRow, fromCol, toRow, toCol)) {
            return null;
        }
        Piece captured = pieceAt(toRow, toCol);
        squares[fromRow][fromCol] = null;
        squares[toRow][toCol] = moving;
        if (captured != null && captured.isKing()) {
            removePlayer(captured.player());
        }
        return captured;
    }

    /** Removes the first piece with this ID; repeated removals are harmless. */
    public void removePiece(String id) {
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                if (squares[row][col] != null && squares[row][col].id().equals(id)) {
                    squares[row][col] = null;
                    return;
                }
            }
        }
    }

    /** Moves a known piece to an empty square without checking its chess movement rule. */
    public boolean relocatePiece(String id, int toRow, int toCol) {
        if (!inBounds(toRow, toCol) || squares[toRow][toCol] != null) return false;
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                if (piece != null && piece.id().equals(id)) {
                    squares[row][col] = null;
                    squares[toRow][toCol] = piece;
                    return true;
                }
            }
        }
        return false;
    }

    /** Removes every piece owned by the specified player. */
    public void removePlayer(int player) {
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                if (squares[row][col] != null && squares[row][col].player() == player) {
                    squares[row][col] = null;
                }
            }
        }
    }

    /** Returns all pieces belonging to a player with their current coordinates. */
    public List<LocatedPiece> piecesFor(int player) {
        List<LocatedPiece> pieces = new ArrayList<>();
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                if (piece != null && piece.player() == player) {
                    pieces.add(new LocatedPiece(row, col, piece));
                }
            }
        }
        return pieces;
    }

    /** Unions each of a player's piece visibility maps at the requested ray depth. */
    public boolean[][] visibilityFor(int player, int depth) {
        boolean[][] union = new boolean[SIZE][SIZE];
        for (LocatedPiece located : piecesFor(player)) {
            boolean[][] pieceBitmap = located.piece().visibilityBitmap(this, located.row(), located.col(), depth);
            for (int row = 0; row < SIZE; row++) {
                for (int col = 0; col < SIZE; col++) {
                    union[row][col] |= pieceBitmap[row][col];
                }
            }
        }
        return union;
    }

    /** Copies only squares selected by the supplied visibility mask. */
    public Board visibleCopy(boolean[][] visibility) {
        Piece[][] copy = new Piece[SIZE][SIZE];
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                if (visibility[row][col]) {
                    copy[row][col] = squares[row][col];
                }
            }
        }
        return new Board(copy);
    }

    /** Renders masked squares as {@code ??}; a {@code null} mask renders the full board. */
    public String render(boolean[][] visibility) {
        StringBuilder output = new StringBuilder("    a   b   c   d   e   f   g   h   i   j\n");
        for (int row = 0; row < SIZE; row++) {
            output.append(String.format("%2d  ", SIZE - row));
            for (int col = 0; col < SIZE; col++) {
                if (visibility != null && !visibility[row][col]) {
                    output.append("??  ");
                } else {
                    Piece piece = squares[row][col];
                    output.append(piece == null ? ".." : "" + piece.player() + piece.initial()).append("  ");
                }
            }
            output.append(String.format("%2d%n", SIZE - row));
        }
        output.append("    a   b   c   d   e   f   g   h   i   j");
        return output.toString();
    }

    /** Returns a compact, non-cryptographic fingerprint for debug logs. */
    public String fingerprint() {
        StringBuilder snapshot = new StringBuilder();
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = squares[row][col];
                snapshot.append(piece == null ? "--" : piece.id()).append('@').append(row).append(',').append(col).append(';');
            }
        }
        return Integer.toHexString(snapshot.toString().hashCode());
    }

    /** Reports whether a row and column identify a square on this board. */
    public static boolean inBounds(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }

    /** A piece together with its row and column. */
    public record LocatedPiece(int row, int col, Piece piece) {
    }

    /** Piece types used in the four fixed starting back ranks. */
    private enum PieceType {
        ROOK("R"), KING("K"), QUEEN("Q");

        private final String idPrefix;

        PieceType(String idPrefix) {
            this.idPrefix = idPrefix;
        }
    }
}
