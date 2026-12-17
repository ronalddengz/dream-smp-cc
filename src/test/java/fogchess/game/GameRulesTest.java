package fogchess.game;

public final class GameRulesTest {
    private GameRulesTest() {
    }

    public static void main(String[] args) {
        testInitialBoardAndCoordinates();
        testPawnVisibilityAndMovement();
        testSlidingPieceBlockersAndKingMovement();
        testTwentyPhaseOrder();
        testGameOverWaitsForVisibilityRound();
        System.out.println("GameRulesTest: all checks passed.");
    }

    private static void testInitialBoardAndCoordinates() {
        Board board = Board.initialPosition();
        for (int player = 1; player <= 4; player++) {
            check(board.piecesFor(player).size() == 8, "each player starts with four back-rank pieces and four pawns");
        }
        check(board.pieceAt(9, 3).initial() == 'R', "player 1 back rank starts with a rook");
        check(board.pieceAt(9, 4).initial() == 'K', "player 1 king starts in the second slot");
        check(board.pieceAt(9, 5).initial() == 'Q', "player 1 queen starts in the third slot");
        check(board.pieceAt(9, 6).initial() == 'R', "player 1 ends with a rook");
        check(board.pieceAt(8, 3).initial() == 'P', "player 1 pawns sit in front of the back rank");
        check(Coordinate.parse("a1").equals(new Coordinate(9, 0)), "a1 maps to the lower-left square");
        check(Coordinate.parse("j10").equals(new Coordinate(0, 9)), "j10 maps to the upper-right square");
        check(new Coordinate(0, 9).notation().equals("j10"), "coordinates format back to chess notation");
    }

    private static void testPawnVisibilityAndMovement() {
        Board board = Board.initialPosition();
        Piece pawn = board.pieceAt(8, 3);
        boolean[][] bitmap = pawn.visibilityBitmap(board, 8, 3, 10);
        check(bitmap[8][3], "a piece sees its own square");
        check(bitmap[7][2] && bitmap[7][3] && bitmap[7][4], "pawn sees forward and both diagonals when empty");
        check(pawn.isLegalMove(board, 8, 3, 7, 3), "pawn advances one square");
        check(!pawn.isLegalMove(board, 8, 3, 6, 3), "pawn cannot advance two squares");
        check(!pawn.isLegalMove(board, 8, 3, 7, 2), "pawn cannot capture an empty diagonal");
        check(board.moveAndReturnCapture(8, 3, 7, 3) == null, "a legal pawn move completes without capture");
        check(board.pieceAt(7, 3) == pawn && board.pieceAt(8, 3) == null, "board applies the pawn move");
    }

    private static void testSlidingPieceBlockersAndKingMovement() {
        Board board = Board.initialPosition();
        Piece rook = board.pieceAt(9, 3);
        boolean[][] blockedView = rook.visibilityBitmap(board, 9, 3, 10);
        check(blockedView[9][3], "rook sees itself");
        check(!blockedView[8][3] && !blockedView[7][3], "rook ray stops at a friendly pawn");

        board.moveAndReturnCapture(8, 3, 7, 3);
        boolean[][] openedView = rook.visibilityBitmap(board, 9, 3, 10);
        check(openedView[8][3], "rook sees the now-empty square before a blocker");
        check(!openedView[7][3], "rook ray does not include its friendly blocker");
        check(rook.isLegalMove(board, 9, 3, 8, 3), "rook can move along an unobstructed ray");
        check(!rook.isLegalMove(board, 9, 3, 7, 3), "rook cannot move through a friendly blocker");

        Piece king = board.pieceAt(9, 4);
        check(king.isLegalMove(board, 9, 4, 8, 3), "king moves one square diagonally");
        check(!king.isLegalMove(board, 9, 4, 7, 4), "king cannot move more than one square");
    }

    private static void testTwentyPhaseOrder() {
        int[] actors = {1, 1, 2, 3, 4, 2, 1, 2, 3, 4, 3, 1, 2, 3, 4, 4, 1, 2, 3, 4};
        boolean[] moves = {true, false, false, false, false, true, false, false, false, false,
                true, false, false, false, false, true, false, false, false, false};
        GameState state = new GameState(2);
        for (int index = 0; index < 20; index++) {
            GamePhase phase = state.currentPhase();
            check(phase.round() == 0 && phase.index() == index, "phase sequence index advances in order");
            check(phase.actor() == actors[index], "phase actor matches the required four-player cycle");
            check(phase.isMove() == moves[index], "move and visibility phases are in the expected slots");
            state.completeLocalPhase(phase);
        }
        check(state.round() == 1 && state.currentPhase().index() == 0, "phase cycle repeats at the next round");

        GameState remoteState = new GameState(1);
        check(remoteState.applyRemoteCompletion(0, 0, 1, GamePhase.Type.MOVE), "peer completion is accepted");
        check(remoteState.applyRemoteCompletion(0, 0, 1, GamePhase.Type.MOVE), "duplicate completion is idempotent");
        check(remoteState.currentPhase().index() == 1, "duplicate completion does not advance twice");
    }

    private static void testGameOverWaitsForVisibilityRound() {
        GameState state = new GameState(1);
        state.eliminate(2);
        state.eliminate(3);
        state.eliminate(4);
        state.recordVisibility(0, 1, "1".repeat(100));
        state.recordVisibility(0, 2, "0".repeat(100));
        state.recordVisibility(0, 3, "0".repeat(100));
        state.recordVisibility(0, 4, "0".repeat(100));
        check(state.aliveCount() == 1, "elimination state leaves one surviving player");
        check(!state.isGameOver(), "game stays connected until the visibility cycle finishes");

        while (state.currentPhase().index() < 19) {
            state.completeLocalPhase(state.currentPhase());
        }
        check(!state.isGameOver(), "game remains active until the final phase is acknowledged");
        state.completeLocalPhase(state.currentPhase());
        check(state.isGameOver(), "game ends after the visibility round following elimination");
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
