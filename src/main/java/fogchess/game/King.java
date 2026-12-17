package fogchess.game;

public final class King extends Piece {
    public King(int player, String id) {
        super(player, id, 'K');
    }

    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        if (depth == 0) {
            return;
        }
        for (int rowStep = -1; rowStep <= 1; rowStep++) {
            for (int colStep = -1; colStep <= 1; colStep++) {
                if ((rowStep != 0 || colStep != 0) && canLand(board, row + rowStep, col + colStep)) {
                    bitmap[row + rowStep][col + colStep] = true;
                }
            }
        }
    }

    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int rowDistance = Math.abs(toRow - fromRow);
        int colDistance = Math.abs(toCol - fromCol);
        return (rowDistance <= 1 && colDistance <= 1 && (rowDistance != 0 || colDistance != 0))
                && canLand(board, toRow, toCol);
    }
}
