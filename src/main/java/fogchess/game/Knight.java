package fogchess.game;

/** An L-shaped leaping piece. */
public final class Knight extends Piece {
    private static final int[][] OFFSETS = {
            {-2, -1}, {-2, 1}, {-1, -2}, {-1, 2},
            {1, -2}, {1, 2}, {2, -1}, {2, 1}
    };

    /** Creates a knight with the supplied owner and stable piece ID. */
    public Knight(int player, String id) {
        super(player, id, 'N');
    }

    /** Marks all on-board knight destinations as visible. */
    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        if (depth == 0) return;
        for (int[] offset : OFFSETS) {
            int targetRow = row + offset[0];
            int targetCol = col + offset[1];
            if (canLand(board, targetRow, targetCol)) bitmap[targetRow][targetCol] = true;
        }
    }

    /** Checks an L-shaped move to an empty square or opponent piece. */
    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int rowDistance = Math.abs(toRow - fromRow);
        int colDistance = Math.abs(toCol - fromCol);
        return rowDistance * colDistance == 2 && canLand(board, toRow, toCol);
    }
}
