package fogchess.game;

/** A diagonal sliding piece. */
public final class Bishop extends Piece {
    private static final int[][] DIRECTIONS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

    /** Creates a bishop with the supplied owner and stable piece ID. */
    public Bishop(int player, String id) {
        super(player, id, 'B');
    }

    /** Marks visible diagonal squares until the depth limit or first blocker. */
    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        addRays(board, row, col, depth, bitmap, DIRECTIONS);
    }

    /** Checks a diagonal move with unobstructed intermediate squares. */
    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        return followsRay(board, fromRow, fromCol, toRow, toCol, DIRECTIONS);
    }
}
