package fogchess.net;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;

public final class PeerRpcHandler {
    private final int localPlayer;
    private final GameState state;
    private final Game game;
    private final boolean verbose;

    public PeerRpcHandler(int localPlayer, GameState state, Game game, boolean verbose) {
        this.localPlayer = localPlayer;
        this.state = state;
        this.game = game;
        this.verbose = verbose;
    }

    public String ping(int sender) {
        requirePlayer(sender);
        return "pong:" + localPlayer;
    }

    public boolean phaseReady(int round, int phaseIndex, int actor, String typeName) {
        GamePhase.Type type = parseType(typeName);
        boolean ready = validActor(actor) && state.isPhaseReady(round, phaseIndex, actor, type);
        debug("phaseReady from P" + actor + " for " + round + ":" + phaseIndex + " = " + ready);
        return ready;
    }

    public boolean phaseEnded(int round, int phaseIndex, int actor, String typeName) {
        GamePhase.Type type = parseType(typeName);
        if (!validActor(actor)) return false;
        boolean accepted = state.applyRemoteCompletion(round, phaseIndex, actor, type);
        debug("phaseEnded from P" + actor + " for " + round + ":" + phaseIndex + " = " + accepted
                + "; " + state.debugSummary());
        return accepted;
    }

    public String visibilityQuery(int round, int phaseIndex, int sender, String bitmap) {
        if (!validActor(sender) || bitmap.length() != 100 || !bitmap.matches("[01]+")) return "!REJECTED";
        if (!state.isPhaseReady(round, phaseIndex, sender, GamePhase.Type.VISIBILITY)) return "!NOT_READY";
        return game.receiveVisibility(round, sender, bitmap);
    }

    public boolean pieceTaken(int captor, String pieceId) {
        if (!validActor(captor) || captor == localPlayer || pieceId == null
                || !pieceId.startsWith("P" + localPlayer + "-")) return false;
        GamePhase phase = state.currentPhase();
        if (!phase.isMove() || phase.actor() != captor) return false;
        return game.receivePieceTaken(captor, pieceId);
    }

    private GamePhase.Type parseType(String typeName) {
        try {
            return GamePhase.Type.valueOf(typeName);
        } catch (RuntimeException exception) {
            throw new IllegalArgumentException("Invalid phase type: " + typeName);
        }
    }

    private boolean validActor(int player) {
        return player >= 1 && player <= 4;
    }

    private void requirePlayer(int player) {
        if (!validActor(player) || player == localPlayer) {
            throw new IllegalArgumentException("Invalid peer player number.");
        }
    }

    private void debug(String message) {
        if (verbose) System.out.println("[debug P" + localPlayer + "] RPC " + message);
    }
}
