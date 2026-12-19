package fogchess.game;

/** Base type for chess pieces, including their identity, movement, and visibility rules. */
public abstract class Piece {
    private final int player;
    private final String id;
    private final char initial;

    /** Creates a piece owned by a player and assigns its stable ID and display initial. */
    protected Piece(int player, String id, char initial) {
        this.player = player;
        this.id = id;
        this.initial = initial;
    }

    /** Returns the owning player number. */
    public int player() {
        return player;
    }

    /** Returns this piece's stable ID, such as {@code P2-K}. */
    public String id() {
        return id;
    }

    /** Returns the single-character board initial. */
    public char initial() {
        return initial;
    }

    /** Reports whether this piece is a king. */
    public boolean isKing() {
        return initial == 'K';
    }

    /** Returns this piece's visibility map using the board's maximum practical ray depth. */
    public final boolean[][] visibilityBitmap(Board board, int row, int col) {
        return visibilityBitmap(board, row, col, Board.SIZE);
    }

    /** Returns this piece's visibility map, limited to the given ray depth where applicable. */
    public final boolean[][] visibilityBitmap(Board board, int row, int col, int depth) {
        boolean[][] bitmap = new boolean[Board.SIZE][Board.SIZE];
        if (!Board.inBounds(row, col)) {
            return bitmap;
        }
        bitmap[row][col] = true;
        addVisibleSquares(board, row, col, Math.max(0, depth), bitmap);
        return bitmap;
    }

    /** Marks the piece-specific destinations visible from its current square. */
    protected abstract void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap);

    /** Reports whether this piece can legally move to the destination on the supplied board. */
    public abstract boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol);

    /** Returns whether a destination is empty or occupied by an opponent. */
    protected final boolean canLand(Board board, int row, int col) {
        if (!Board.inBounds(row, col)) {
            return false;
        }
        Piece target = board.pieceAt(row, col);
        return target == null || target.player() != player;
    }

    /** Returns whether a square is in bounds and empty. */
    protected final boolean isEmpty(Board board, int row, int col) {
        return Board.inBounds(row, col) && board.pieceAt(row, col) == null;
    }

    /** Marks unobstructed ray squares, including an opponent at the first occupied square. */
    protected final void addRays(Board board, int row, int col, int depth, boolean[][] bitmap, int[][] directions) {
        for (int[] direction : directions) {
            for (int distance = 1; distance <= depth; distance++) {
                int targetRow = row + direction[0] * distance;
                int targetCol = col + direction[1] * distance;
                if (!Board.inBounds(targetRow, targetCol)) {
                    break;
                }
                Piece target = board.pieceAt(targetRow, targetCol);
                if (target == null) {
                    bitmap[targetRow][targetCol] = true;
                    continue;
                }
                if (target.player() != player) {
                    bitmap[targetRow][targetCol] = true;
                }
                break;
            }
        }
    }

    /** Checks a rook, bishop, or queen move along one of the supplied ray directions. */
    protected final boolean followsRay(Board board, int fromRow, int fromCol, int toRow, int toCol,
                                       int[][] directions) {
        int deltaRow = toRow - fromRow;
        int deltaCol = toCol - fromCol;
        for (int[] direction : directions) {
            if (!aligned(deltaRow, deltaCol, direction)) {
                continue;
            }
            int distance = Math.max(Math.abs(deltaRow), Math.abs(deltaCol));
            for (int step = 1; step <= distance; step++) {
                int row = fromRow + direction[0] * step;
                int col = fromCol + direction[1] * step;
                if (!Board.inBounds(row, col)) {
                    return false;
                }
                if (step == distance) {
                    return canLand(board, row, col);
                }
                if (board.pieceAt(row, col) != null) {
                    return false;
                }
            }
        }
        return false;
    }

    /** Checks that a displacement points along the given unit direction. */
    private boolean aligned(int deltaRow, int deltaCol, int[] direction) {
        if (direction[0] == 0) {
            return deltaRow == 0 && deltaCol * direction[1] > 0;
        }
        if (direction[1] == 0) {
            return deltaCol == 0 && deltaRow * direction[0] > 0;
        }
        return Math.abs(deltaRow) == Math.abs(deltaCol)
                && deltaRow * direction[0] > 0 && deltaCol * direction[1] > 0;
    }
}
