package fogchess.net;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;

/** Validates and handles XML-RPC requests from the other three players. */
public final class PeerRpcHandler {
    private final int localPlayer;
    private final GameState state;
    private final Game game;
    private final boolean verbose;
    private PeerNetwork network;

    /** Creates the RPC adapter for the local player and game state. */
    public PeerRpcHandler(int localPlayer, GameState state, Game game, boolean verbose) {
        this.localPlayer = localPlayer;
        this.state = state;
        this.game = game;
        this.verbose = verbose;
    }

    /** Supplies the network used to service visibility protocol requests. */
    void attachNetwork(PeerNetwork network) {
        this.network = network;
    }

    /** Answers a connection probe from another configured player. */
    public String ping(int sender) {
        requirePlayer(sender);
        return "pong:" + localPlayer;
    }

    /** Reports whether the advertised phase is the local process's current phase. */
    public boolean phaseReady(int round, int phaseIndex, int actor, String typeName) {
        GamePhase.Type type = parseType(typeName);
        boolean ready = validActor(actor) && state.isPhaseReady(round, phaseIndex, actor, type);
        debug("phaseReady from P" + actor + " for " + round + ":" + phaseIndex + " = " + ready);
        return ready;
    }

    /** Applies a phase completion and its public terminal bit. */
    public boolean phaseEnded(int round, int phaseIndex, int actor, String typeName, boolean gameOver) {
        GamePhase.Type type = parseType(typeName);
        if (!validActor(actor) || (gameOver && type != GamePhase.Type.VISIBILITY)) return false;
        boolean accepted = state.applyRemoteCompletion(round, phaseIndex, actor, type);
        if (accepted && gameOver) state.markGameOver();
        if (accepted && type == GamePhase.Type.VISIBILITY) {
            network.clearVisibilitySession(new GamePhase(round, phaseIndex, actor, type));
        }
        debug("phaseEnded from P" + actor + " for " + round + ":" + phaseIndex + " = " + accepted
                + "; " + state.debugSummary());
        return accepted;
    }

    /** Starts this owner's share generation for an observer's visibility calculation. */
    public boolean prepareVisibilityInputs(int round, int phaseIndex, int observer) throws Exception {
        if (!state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY)) return false;
        return network.prepareLocalVisibilityInputs(round, phaseIndex, observer);
    }

    /** Accepts one owner's encoded input shares for the current visibility phase. */
    public boolean storeVisibilityInput(int round, int phaseIndex, int observer,
                                        int owner, String payload) {
        if (!state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY)) return false;
        return network.storeVisibilityInput(round, phaseIndex, observer, owner, payload);
    }

    /** Computes and distributes this participant's shares for one circuit layer. */
    public boolean processVisibilityLayer(int round, int phaseIndex, int observer, int layer) throws Exception {
        if (!state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY)) return false;
        return network.processVisibilityLayer(round, phaseIndex, observer, layer);
    }

    /** Accepts one participant's degree-reduction shares for a circuit layer. */
    public boolean storeVisibilityReduction(int round, int phaseIndex, int observer,
                                            int owner, int layer, String payload) {
        if (!state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY)) return false;
        return network.storeVisibilityReduction(round, phaseIndex, observer, owner, layer, payload);
    }

    /** Checks the observer role and active phase before returning an output share. */
    public Object visibilityOutputShare(int round, int phaseIndex, int observer, int requester) {
        if (!validActor(observer) || requester != observer || localPlayer == observer
                || !state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY)) {
            return Boolean.FALSE;
        }
        return network.visibilityOutputShare(round, phaseIndex, observer, requester);
    }

    /** Applies a victim-owned piece ID from the active player's private capture notice. */
    public boolean pieceTaken(String pieceId) {
        if (pieceId == null) return false;
        GamePhase phase = state.currentPhase();
        if (!phase.isMove() || phase.actor() == localPlayer) return false;
        return game.receivePieceTaken(pieceId);
    }

    /** Converts an RPC phase type string into the internal enum. */
    private GamePhase.Type parseType(String typeName) {
        try {
            return GamePhase.Type.valueOf(typeName);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid phase type: " + typeName);
        }
    }

    /** Checks whether a player number is within the fixed game. */
    private boolean validActor(int player) {
        return player >= 1 && player <= 4;
    }

    /** Requires a valid remote player rather than this local player. */
    private void requirePlayer(int player) {
        if (!validActor(player) || player == localPlayer) {
            throw new IllegalArgumentException("Invalid peer player number.");
        }
    }

    /** Writes an RPC diagnostic when verbose mode is enabled. */
    private void debug(String message) {
        if (verbose) System.out.println("[debug P" + localPlayer + "] RPC " + message);
    }
}
