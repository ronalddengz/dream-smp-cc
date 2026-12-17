package fogchess.game;

public final class Bishop extends Piece {
    private static final int[][] DIRECTIONS = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};

    public Bishop(int player, String id) {
        super(player, id, 'B');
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
