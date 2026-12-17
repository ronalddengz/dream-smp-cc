package fogchess.game;

/** Shared movement and visibility helpers for all board pieces. */
public abstract class Piece {
    private final int player;
    private final String id;
    private final char initial;

    protected Piece(int player, String id, char initial) {
        this.player = player;
        this.id = id;
        this.initial = initial;
    }

    public int player() {
        return player;
    }

    public String id() {
        return id;
    }

    public char initial() {
        return initial;
    }

    public boolean isKing() {
        return initial == 'K';
    }

    /** Defaults to the board's full practical range; callers can cap it for SMPC work. */
    public final boolean[][] visibilityBitmap(Board board, int row, int col) {
        return visibilityBitmap(board, row, col, Board.SIZE);
    }

    public final boolean[][] visibilityBitmap(Board board, int row, int col, int depth) {
        boolean[][] bitmap = new boolean[Board.SIZE][Board.SIZE];
        if (!Board.inBounds(row, col)) {
            return bitmap;
        }
        bitmap[row][col] = true;
        addVisibleSquares(board, row, col, Math.max(0, depth), bitmap);
        return bitmap;
    }

    protected abstract void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap);

    public abstract boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol);

    protected final boolean canLand(Board board, int row, int col) {
        if (!Board.inBounds(row, col)) {
            return false;
        }
        Piece target = board.pieceAt(row, col);
        return target == null || target.player() != player;
    }

    protected final boolean isEmpty(Board board, int row, int col) {
        return Board.inBounds(row, col) && board.pieceAt(row, col) == null;
    }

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
