package fogchess.game;

/** A sliding piece that moves along ranks and files. */
public final class Rook extends Piece {
    private static final int[][] DIRECTIONS = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};

    /** Creates a rook with the supplied owner and stable piece ID. */
    public Rook(int player, String id) {
        super(player, id, 'R');
    }

    /** Marks unobstructed rook rays up to the depth limit. */
    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        addRays(board, row, col, depth, bitmap, DIRECTIONS);
    }

    /** Checks a legal rook ray move. */
    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        return followsRay(board, fromRow, fromCol, toRow, toCol, DIRECTIONS);
    }
}
