import java.util.Scanner;

public class Main {
    private static final int SIZE = 10;
    private static final Piece[][] board = new Piece[SIZE][SIZE];
    private static final Scanner scanner = new Scanner(System.in);

    private static class Piece {
        int owner;
        String type;

        Piece(int owner, String type) {
            this.owner = owner;
            this.type = type;
        }

        String symbol() {
            return owner + type;
        }
    }

    public static void main(String[] args) {
        setUpBoard();

        int currentPlayer = 1;
        while (true) {
            printBoard(currentPlayer);
            System.out.println("Player " + currentPlayer + ", enter: fromRow fromCol toRow toCol");
            System.out.println("Type 'quit' to stop.");
            System.out.print("> ");

            String input = scanner.nextLine().trim();
            if (input.equalsIgnoreCase("quit")) {
                break;
            }

            String[] parts = input.split("\\s+");
            if (parts.length != 4) {
                System.out.println("Enter four numbers, such as: 1 3 2 3");
                continue;
            }

            int fromRow;
            int fromCol;
            int toRow;
            int toCol;
            try {
                fromRow = Integer.parseInt(parts[0]);
                fromCol = Integer.parseInt(parts[1]);
                toRow = Integer.parseInt(parts[2]);
                toCol = Integer.parseInt(parts[3]);
            } catch (NumberFormatException exception) {
                System.out.println("Rows and columns must be numbers.");
                continue;
            }

            if (!isOnBoard(fromRow, fromCol) || !isOnBoard(toRow, toCol)) {
                System.out.println("Rows and columns must be between 0 and 9.");
                continue;
            }

            Piece movingPiece = board[fromRow][fromCol];
            if (movingPiece == null || movingPiece.owner != currentPlayer) {
                System.out.println("Choose one of your own pieces.");
                continue;
            }

            Piece target = board[toRow][toCol];
            if (target != null && target.owner == currentPlayer) {
                System.out.println("You cannot move onto your own piece.");
                continue;
            }

            if (!isLegalMove(movingPiece, fromRow, fromCol, toRow, toCol)) {
                System.out.println("That move is not allowed.");
                continue;
            }

            if (target != null) {
                System.out.println("Player " + currentPlayer + " captured " + target.symbol() + ".");
                if (target.type.equals("K")) {
                    System.out.println("Player " + currentPlayer + " wins by capturing Player "
                            + target.owner + "'s king!");
                    break;
                }
            }

            board[toRow][toCol] = movingPiece;
            board[fromRow][fromCol] = null;
            currentPlayer = currentPlayer % 4 + 1;
        }

        System.out.println("Game ended.");
    }

    private static void setUpBoard() {
        // Player 1 starts at the top, then the other players go clockwise.
        addPiece(1, "R", 0, 3);
        addPiece(1, "K", 0, 4);
        addPiece(1, "Q", 0, 5);
        addPiece(1, "R", 0, 6);
        for (int col = 3; col <= 6; col++) {
            addPiece(1, "P", 1, col);
        }

        addPiece(2, "R", 3, 9);
        addPiece(2, "K", 4, 9);
        addPiece(2, "Q", 5, 9);
        addPiece(2, "R", 6, 9);
        for (int row = 3; row <= 6; row++) {
            addPiece(2, "P", row, 8);
        }

        addPiece(3, "R", 9, 6);
        addPiece(3, "K", 9, 5);
        addPiece(3, "Q", 9, 4);
        addPiece(3, "R", 9, 3);
        for (int col = 3; col <= 6; col++) {
            addPiece(3, "P", 8, col);
        }

        addPiece(4, "R", 6, 0);
        addPiece(4, "K", 5, 0);
        addPiece(4, "Q", 4, 0);
        addPiece(4, "R", 3, 0);
        for (int row = 3; row <= 6; row++) {
            addPiece(4, "P", row, 1);
        }
    }

    private static void addPiece(int owner, String type, int row, int col) {
        board[row][col] = new Piece(owner, type);
    }

    private static void printBoard(int viewer) {
        boolean[][] visible = getVisibleSquares(viewer);

        System.out.println();
        System.out.println("Board as seen by Player " + viewer + ":");
        System.out.print("   ");
        for (int col = 0; col < SIZE; col++) {
            System.out.print(col + "  ");
        }
        System.out.println();

        for (int row = 0; row < SIZE; row++) {
            System.out.printf("%2d ", row);
            for (int col = 0; col < SIZE; col++) {
                Piece piece = board[row][col];
                String square;
                if (!visible[row][col]) {
                    square = "?";
                } else if (piece == null) {
                    square = ".";
                } else {
                    square = piece.symbol();
                }
                System.out.printf("%-3s", square);
            }
            System.out.println();
        }
        System.out.println("Piece codes: 1-4 = player, P = pawn, R = rook, K = king, Q = queen.");
        System.out.println(". = empty; ? = unseen.");
    }

    private static boolean[][] getVisibleSquares(int viewer) {
        boolean[][] visible = new boolean[SIZE][SIZE];
        for (int row = 0; row < SIZE; row++) {
            for (int col = 0; col < SIZE; col++) {
                Piece piece = board[row][col];
                if (piece != null && piece.owner == viewer) {
                    visible[row][col] = true;
                    addPieceVisibility(piece, row, col, visible);
                }
            }
        }
        return visible;
    }

    private static void addPieceVisibility(Piece piece, int row, int col, boolean[][] visible) {
        if (piece.type.equals("R") || piece.type.equals("Q")) {
            for (int rowStep = -1; rowStep <= 1; rowStep++) {
                for (int colStep = -1; colStep <= 1; colStep++) {
                    boolean straight = rowStep == 0 || colStep == 0;
                    boolean diagonal = Math.abs(rowStep) == Math.abs(colStep);
                    if ((rowStep != 0 || colStep != 0)
                            && (piece.type.equals("Q") ? straight || diagonal : straight)) {
                        revealRay(row, col, rowStep, colStep, visible);
                    }
                }
            }
        } else if (piece.type.equals("K")) {
            revealNearbySquares(row, col, 1, visible);
        } else {
            int rowStep = 0;
            int colStep = 0;
            if (piece.owner == 1) rowStep = 1;
            if (piece.owner == 2) colStep = -1;
            if (piece.owner == 3) rowStep = -1;
            if (piece.owner == 4) colStep = 1;

            revealSquare(row + rowStep, col + colStep, visible);
            int sideRow = colStep;
            int sideCol = -rowStep;
            revealSquare(row + rowStep + sideRow, col + colStep + sideCol, visible);
            revealSquare(row + rowStep - sideRow, col + colStep - sideCol, visible);
        }
    }

    private static void revealRay(int row, int col, int rowStep, int colStep, boolean[][] visible) {
        int nextRow = row + rowStep;
        int nextCol = col + colStep;
        while (isOnBoard(nextRow, nextCol)) {
            visible[nextRow][nextCol] = true;
            if (board[nextRow][nextCol] != null) {
                break;
            }
            nextRow += rowStep;
            nextCol += colStep;
        }
    }

    private static void revealNearbySquares(int row, int col, int distance, boolean[][] visible) {
        for (int rowStep = -distance; rowStep <= distance; rowStep++) {
            for (int colStep = -distance; colStep <= distance; colStep++) {
                revealSquare(row + rowStep, col + colStep, visible);
            }
        }
    }

    private static void revealSquare(int row, int col, boolean[][] visible) {
        if (isOnBoard(row, col)) {
            visible[row][col] = true;
        }
    }

    private static boolean isLegalMove(Piece piece, int fromRow, int fromCol, int toRow, int toCol) {
        int rowChange = toRow - fromRow;
        int colChange = toCol - fromCol;
        Piece target = board[toRow][toCol];

        if (piece.type.equals("P")) {
            int forwardRow = 0;
            int forwardCol = 0;
            if (piece.owner == 1) forwardRow = 1;
            if (piece.owner == 2) forwardCol = -1;
            if (piece.owner == 3) forwardRow = -1;
            if (piece.owner == 4) forwardCol = 1;

            int sideRow = forwardCol;
            int sideCol = -forwardRow;
            if (rowChange == forwardRow && colChange == forwardCol) {
                return target == null;
            }
            boolean oneStepDiagonal =
                    rowChange == forwardRow + sideRow && colChange == forwardCol + sideCol
                    || rowChange == forwardRow - sideRow && colChange == forwardCol - sideCol;
            return oneStepDiagonal && target != null;
        }

        if (piece.type.equals("K")) {
            return Math.abs(rowChange) <= 1 && Math.abs(colChange) <= 1
                    && (rowChange != 0 || colChange != 0);
        }

        boolean straight = rowChange == 0 || colChange == 0;
        boolean diagonal = Math.abs(rowChange) == Math.abs(colChange);
        if (piece.type.equals("R") && !straight) return false;
        if (piece.type.equals("Q") && !straight && !diagonal) return false;
        return isPathClear(fromRow, fromCol, toRow, toCol);
    }

    private static boolean isPathClear(int fromRow, int fromCol, int toRow, int toCol) {
        int rowStep = Integer.compare(toRow, fromRow);
        int colStep = Integer.compare(toCol, fromCol);
        int row = fromRow + rowStep;
        int col = fromCol + colStep;

        while (row != toRow || col != toCol) {
            if (board[row][col] != null) {
                return false;
            }
            row += rowStep;
            col += colStep;
        }
        return true;
    }

    private static boolean isOnBoard(int row, int col) {
        return row >= 0 && row < SIZE && col >= 0 && col < SIZE;
    }
}
