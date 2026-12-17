package fogchess.game;

public final class Pawn extends Piece {
    private final int forwardRow;
    private final int forwardCol;

    public Pawn(int player, String id) {
        super(player, id, 'P');
        int[][] directions = {{-1, 0}, {0, 1}, {1, 0}, {0, -1}};
        forwardRow = directions[player - 1][0];
        forwardCol = directions[player - 1][1];
    }

    @Override
    protected void addVisibleSquares(Board board, int row, int col, int depth, boolean[][] bitmap) {
        if (depth == 0) {
            return;
        }
        // A pawn sees its forward square and both diagonals, even when they are empty.
        int leftRow = row + forwardRow + forwardCol;
        int leftCol = col + forwardCol - forwardRow;
        int rightRow = row + forwardRow - forwardCol;
        int rightCol = col + forwardCol + forwardRow;
        markIfOnBoard(bitmap, row + forwardRow, col + forwardCol);
        markIfOnBoard(bitmap, leftRow, leftCol);
        markIfOnBoard(bitmap, rightRow, rightCol);
    }

    @Override
    public boolean isLegalMove(Board board, int fromRow, int fromCol, int toRow, int toCol) {
        int deltaRow = toRow - fromRow;
        int deltaCol = toCol - fromCol;
        if (deltaRow == forwardRow && deltaCol == forwardCol) {
            return isEmpty(board, toRow, toCol);
        }
        boolean diagonal = (deltaRow == forwardRow + forwardCol && deltaCol == forwardCol - forwardRow)
                || (deltaRow == forwardRow - forwardCol && deltaCol == forwardCol + forwardRow);
        Piece target = Board.inBounds(toRow, toCol) ? board.pieceAt(toRow, toCol) : null;
        return diagonal && target != null && target.player() != player();
    }

    private void markIfOnBoard(boolean[][] bitmap, int row, int col) {
        if (Board.inBounds(row, col)) {
            bitmap[row][col] = true;
        }
    }
}
