package fogchess.game;

public final class Queen extends Piece {
    private static final int[][] DIRECTIONS = {
            {-1, 0}, {1, 0}, {0, -1}, {0, 1},
            {-1, -1}, {-1, 1}, {1, -1}, {1, 1}
    };

    public Queen(int player, String id) {
        super(player, id, 'Q');
    }

    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        addRays(board, row, col, depth, bitmap, DIRECTIONS);
    }

    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        return followsRay(board, fromRow, fromCol, toRow, toCol, DIRECTIONS);
    }
}
