package fogchess.game;

import fogchess.net.PeerNetwork;

import java.util.Scanner;

/** Owns one player's private pieces and the latest rendered view of the shared board. */
public final class Game {
    public static final int VISIBILITY_DEPTH = 10;

    private final int player;
    private final GameState state;
    private final boolean verbose;
    private final Board ownBoard;
    private Board visibleBoard = new Board();
    private boolean[][] localVisibility = new boolean[Board.SIZE][Board.SIZE];
    private PeerNetwork network;

    /** Creates one player's state with only that player's pieces in its private board. */
    public Game(int player, GameState state, boolean verbose) {
        this.player = player;
        this.state = state;
        this.verbose = verbose;
        this.ownBoard = Board.initialPositionFor(player);
    }

    /** Supplies the network used to send private capture notices. */
    public void attachNetwork(PeerNetwork network) {
        this.network = network;
    }

    /** Initializes the first view from the publicly known starting position. */
    public void refreshLocalView() {
        // The fixed starting position is public, so initialize an accurate view before the first turn.
        Board initialBoard = Board.initialPosition();
        localVisibility = initialBoard.visibilityFor(player, VISIBILITY_DEPTH);
        visibleBoard = initialBoard.visibleCopy(localVisibility);
    }

    /** Prints this process's current view at the beginning of a move phase. */
    public void printBoardAtMoveStart(GamePhase phase) {
        System.out.println("\n" + phase.description() + " — Player " + player + " view");
        System.out.println(visibleBoard.render(localVisibility));
    }

    /** Prompts the active player, validates one move, updates local boards, and sends capture notices. */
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
                Piece moving = visibleBoard.pieceAt(from.row(), from.col());
                if (moving == null || moving.player() != player) {
                    throw new IllegalArgumentException("The source square does not contain one of your pieces.");
                }
                if (!moving.isLegalMove(visibleBoard, from.row(), from.col(), to.row(), to.col())) {
                    throw new IllegalArgumentException("That piece cannot make this move on the local board.");
                }
                if (!localVisibility[to.row()][to.col()]) {
                    throw new IllegalArgumentException("The destination is not in your current visibility map.");
                }

                Piece captured = visibleBoard.moveAndReturnCapture(from.row(), from.col(), to.row(), to.col());
                if (!ownBoard.relocatePiece(moving.id(), to.row(), to.col())) {
                    throw new IllegalStateException("Could not update the private piece board.");
                }
                if (captured != null) {
                    if (captured.isKing()) {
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

    /** Applies a private capture notice that contains only this owner's piece ID. */
    public boolean receivePieceTaken(String pieceId) {
        if (pieceId == null || !pieceId.startsWith("P" + player + "-")) {
            return false;
        }
        Piece captured = findPiece(pieceId);
        if (captured == null) {
            // A repeated direct notice is harmless after a reply was lost.
            return true;
        }
        visibleBoard.removePiece(pieceId);
        ownBoard.removePiece(pieceId);
        if (captured.isKing()) {
            ownBoard.removePlayer(player);
            visibleBoard.removePlayer(player);
            localVisibility = new boolean[Board.SIZE][Board.SIZE];
            state.eliminate(player);
        }
        log("Received private capture notice for " + pieceId);
        return true;
    }

    /** Builds this owner's secret inputs for a visibility circuit. */
    public int[] visibilityInput(int observer) {
        if (observer < 1 || observer > 4) {
            throw new IllegalArgumentException("There are exactly four players.");
        }
        int tileCount = Board.SIZE * Board.SIZE;
        int identityCount = PieceIdentity.values().length;
        int baseLength = tileCount * (1 + identityCount);
        int moveLength = observer == player ? tileCount * tileCount : 0;
        int[] input = new int[baseLength + moveLength];
        for (Board.LocatedPiece located : ownBoard.piecesFor(player)) {
            int square = located.row() * Board.SIZE + located.col();
            input[square] = 1;
            int identity = PieceIdentity.fromId(located.piece().id()).slot();
            input[tileCount + identity * tileCount + square] = 1;
            if (observer == player) {
                Board empty = new Board();
                empty.placePiece(located.row(), located.col(), located.piece());
                boolean[][] moves = located.piece().visibilityBitmap(empty,
                        located.row(), located.col(), VISIBILITY_DEPTH);
                int moveOffset = baseLength + square * tileCount;
                for (int row = 0; row < Board.SIZE; row++) {
                    for (int col = 0; col < Board.SIZE; col++) {
                        if (moves[row][col]) input[moveOffset + row * Board.SIZE + col] = 1;
                    }
                }
            }
        }
        return input;
    }

    /** Stores the observer's reconstructed mask and rebuilds its rendered board from visible identities. */
    public void recordLocalVisibility(VisibilityResult result) {
        boolean[][] visibility = result.bitmap();
        state.recordVisibility(player, visibility);
        if (GameState.isEmptyBitmap(GameState.encodeBitmap(visibility))) {
            ownBoard.removePlayer(player);
        }
        localVisibility = visibility;
        visibleBoard = new Board();
        for (VisiblePiece visible : result.pieces()) {
            if (!Board.inBounds(visible.row(), visible.col()) || !visibility[visible.row()][visible.col()]) {
                throw new IllegalArgumentException("SMPC returned a piece outside the visibility map.");
            }
            visibleBoard.placePiece(visible.row(), visible.col(),
                    Board.pieceFromDescriptor(visible.player(), visible.id(), visible.initial()));
        }
        log("Built rendered view from SMPC output containing " + result.pieces().size() + " visible pieces.");
    }

    /** Returns the latest rendered view as terminal text. */
    public String renderCurrentView() {
        return visibleBoard.render(localVisibility);
    }

    /** Returns the current game-state summary used by debug output. */
    public String debugState() {
        return state.debugSummary();
    }

    /** Prints a debug message only when verbose output is enabled. */
    public void log(String message) {
        if (verbose) {
            System.out.println("[debug P" + player + "] " + message);
        }
    }

    /** Finds an owned piece by stable ID on the private board. */
    private Piece findPiece(String id) {
        for (int row = 0; row < Board.SIZE; row++) {
            for (int col = 0; col < Board.SIZE; col++) {
                Piece piece = ownBoard.pieceAt(row, col);
                if (piece != null && piece.id().equals(id)) return piece;
            }
        }
        return null;
    }

    /** Checks whether any owned piece has a legal move on the visible board. */
    private boolean hasLegalMove() {
        for (Board.LocatedPiece located : ownBoard.piecesFor(player)) {
            for (int row = 0; row < Board.SIZE; row++) {
                for (int col = 0; col < Board.SIZE; col++) {
                    if (located.piece().isLegalMove(visibleBoard, located.row(), located.col(), row, col)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

}
