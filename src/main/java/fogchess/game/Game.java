package fogchess.game;

import fogchess.net.PeerNetwork;

import java.util.Scanner;
import java.util.Map;

public final class Game {
    public static final int VISIBILITY_DEPTH = 10;

    private final int player;
    private final GameState state;
    private final boolean verbose;
    private final Board ownBoard = Board.initialPosition();
    private Board visibleBoard = new Board();
    private boolean[][] localVisibility = new boolean[Board.SIZE][Board.SIZE];
    private PeerNetwork network;

    public Game(int player, GameState state, boolean verbose) {
        this.player = player;
        this.state = state;
        this.verbose = verbose;
    }

    public void attachNetwork(PeerNetwork network) {
        this.network = network;
    }

    public boolean[][] calculateVisibility() {
        boolean[][] bitmap = ownBoard.visibilityFor(player, VISIBILITY_DEPTH);
        log("Visibility calculation: depth=" + VISIBILITY_DEPTH + ", bits="
                + countVisible(bitmap) + ", board=" + ownBoard.fingerprint());
        return bitmap;
    }

    public void refreshLocalView() {
        localVisibility = calculateVisibility();
        visibleBoard = ownBoard.visibleCopy(localVisibility);
    }

    public void printBoardAtMoveStart(GamePhase phase) {
        System.out.println("\n" + phase.description() + " — Player " + player + " view");
        System.out.println(visibleBoard.render(localVisibility));
    }

    public void takeTurn(Scanner input) {
        System.out.println("Move format: a1-b2 (files a-j, ranks 1-10).");
        if (!hasLegalMove()) {
            System.out.println("No legal moves are available; this move phase is passed.");
            log("No legal local move found; automatically passing.");
            return;
        }

        while (true) {
            System.out.print("Player " + player + "> ");
            String line = input.nextLine().trim();
            if (line.equalsIgnoreCase("help")) {
                System.out.println("Enter a legal move such as d2-d3. Coordinates use files a-j and ranks 1-10.");
                continue;
            }
            try {
                String[] coordinates = line.split("[-\\s]+", -1);
                if (coordinates.length != 2) {
                    throw new IllegalArgumentException("Enter a move as from-to, for example d2-d3.");
                }
                Coordinate from = Coordinate.parse(coordinates[0]);
                Coordinate to = Coordinate.parse(coordinates[1]);
                Piece moving = ownBoard.pieceAt(from.row(), from.col());
                if (moving == null || moving.player() != player) {
                    throw new IllegalArgumentException("The source square does not contain one of your pieces.");
                }
                if (!moving.isLegalMove(ownBoard, from.row(), from.col(), to.row(), to.col())) {
                    throw new IllegalArgumentException("That piece cannot make this move on the local board.");
                }
                if (!localVisibility[to.row()][to.col()]) {
                    throw new IllegalArgumentException("The destination is not in your current visibility map.");
                }

                Piece captured = ownBoard.moveAndReturnCapture(from.row(), from.col(), to.row(), to.col());
                if (captured != null) {
                    if (captured.isKing()) {
                        ownBoard.removePlayer(captured.player());
                        state.eliminate(captured.player());
                    }
                    network.notifyPieceTaken(captured.player(), captured.id());
                    System.out.println("Captured a piece belonging to player " + captured.player() + ".");
                }
                System.out.println("Move complete.");
                log("Local move=" + from.notation() + "-" + to.notation() + ", board=" + ownBoard.fingerprint());
                return;
            } catch (IllegalArgumentException exception) {
                System.out.println(exception.getMessage());
            }
        }
    }

    public boolean receivePieceTaken(int captor, String pieceId) {
        if (pieceId == null || !pieceId.startsWith("P" + player + "-")) {
            return false;
        }
        Piece captured = findPiece(pieceId);
        if (captured == null) {
            // A repeated direct notice is harmless after a reply was lost.
            return true;
        }
        ownBoard.removePiece(pieceId);
        if (captured.isKing()) {
            ownBoard.removePlayer(player);
            state.eliminate(player);
        }
        log("Received private capture notice from player " + captor + " for " + pieceId);
        return true;
    }

    public String receiveVisibility(int round, int fromPlayer, String bitmap) {
        state.recordVisibility(round, fromPlayer, bitmap);
        if (GameState.isEmptyBitmap(bitmap)) {
            ownBoard.removePlayer(fromPlayer);
        }
        String response = ownBoard.describePiecesInVisibility(player, decodeBitmap(bitmap));
        log("Received raw visibility bitmap from player " + fromPlayer + " for round " + round
                + " (" + bitmap.chars().filter(character -> character == '1').count() + " visible cells)");
        return response;
    }

    public void recordLocalVisibility(int round, boolean[][] visibility,
                                     Map<Integer, String> returnedPieces) {
        state.recordVisibility(round, player, visibility);
        if (GameState.isEmptyBitmap(GameState.encodeBitmap(visibility))) {
            ownBoard.removePlayer(player);
        }
        localVisibility = visibility;
        visibleBoard = new Board();
        for (Board.LocatedPiece located : ownBoard.piecesFor(player)) {
            if (visibility[located.row()][located.col()]) {
                visibleBoard.placePiece(located.row(), located.col(), located.piece());
            }
        }
        for (Map.Entry<Integer, String> entry : returnedPieces.entrySet()) {
            addReturnedPieces(entry.getKey(), entry.getValue(), visibility);
        }
        long returnedCount = returnedPieces.values().stream()
                .filter(value -> value != null && !value.isEmpty())
                .mapToLong(value -> value.split(";").length)
                .sum();
        log("Built rendered view from local pieces and " + returnedCount + " peer-reported pieces.");
    }

    public String renderCurrentView() {
        return visibleBoard.render(localVisibility);
    }

    public String debugState() {
        return state.debugSummary();
    }

    public void log(String message) {
        if (verbose) {
            System.out.println("[debug P" + player + "] " + message);
        }
    }

    private Piece findPiece(String id) {
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                Piece piece = ownBoard.pieceAt(row, col);
                if (piece != null && piece.id().equals(id)) return piece;
            }
        }
        return null;
    }

    private int countVisible(boolean[][] visibility) {
        int count = 0;
        for (boolean[] row : visibility) {
            for (boolean cell : row) if (cell) count++;
        }
        return count;
    }

    private boolean hasLegalMove() {
        for (Board.LocatedPiece located : ownBoard.piecesFor(player)) {
            for (int row = 0; row < Board.SIZE; row++) {
                for (int col = 0; col < Board.SIZE; col++) {
                    if (located.piece().isLegalMove(ownBoard, located.row(), located.col(), row, col)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private void addReturnedPieces(int owner, String descriptors, boolean[][] visibility) {
        if (descriptors == null || descriptors.isEmpty()) return;
        for (String descriptor : descriptors.split(";")) {
            String[] fields = descriptor.split(",", -1);
            if (fields.length != 4 || !fields[0].startsWith("P" + owner + "-")) {
                throw new IllegalArgumentException("Peer returned an invalid piece descriptor.");
            }
            char initial = fields[1].charAt(0);
            int row = Integer.parseInt(fields[2]);
            int col = Integer.parseInt(fields[3]);
            if (!Board.inBounds(row, col) || !visibility[row][col]) {
                throw new IllegalArgumentException("Peer returned a piece outside the visibility map.");
            }
            Piece piece = Board.pieceFromDescriptor(owner, fields[0], initial);
            visibleBoard.placePiece(row, col, piece);
        }
    }

    private boolean[][] decodeBitmap(String bitmap) {
        boolean[][] visibility = new boolean[Board.SIZE][Board.SIZE];
        if (bitmap.length() != Board.SIZE * Board.SIZE) {
            throw new IllegalArgumentException("Visibility bitmap must contain 100 binary digits.");
        }
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                visibility[row][col] = bitmap.charAt(row * Board.SIZE + col) == '1';
            }
        }
        return visibility;
    }
}
