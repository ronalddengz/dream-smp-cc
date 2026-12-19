package fogchess.game;

/** A sliding piece that moves along ranks, files, and diagonals. */
public final class Queen extends Piece {
    private static final int[][] DIRECTIONS = {
            {-1, 0}, {1, 0}, {0, -1}, {0, 1},
            {-1, -1}, {-1, 1}, {1, -1}, {1, 1}
    };

    /** Creates a queen with the supplied owner and stable piece ID. */
    public Queen(int player, String id) {
        super(player, id, 'Q');
    }

    /** Marks unobstructed queen rays up to the depth limit. */
    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        addRays(board, row, col, depth, bitmap, DIRECTIONS);
    }

    /** Checks a legal queen ray move. */
    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        return followsRay(board, fromRow, fromCol, toRow, toCol, DIRECTIONS);
    }
}
