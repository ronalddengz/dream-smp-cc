package fogchess.game;

public final class Knight extends Piece {
    private static final int[][] OFFSETS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };

    public Knight(int player, String id) {
        super(player, id, 'N');
    }

    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        if (depth == 0) return;
        for (int[] offset : OFFSETS) {
            int targetRow = row + offset[0];
            int targetCol = col + offset[1];
            if (canLand(board, targetRow, targetCol)) bitmap[targetRow][targetCol] = true;
        }
    }

    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int rowDistance = Math.abs(toRow - fromRow);
        int colDistance = Math.abs(toCol - fromCol);
        return rowDistance * colDistance == 2 && canLand(board, toRow, toCol);
    }
}
