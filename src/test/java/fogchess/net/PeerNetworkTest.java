package fogchess.net;

import fogchess.game.Board;
import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

/** Standalone loopback check for XML-RPC phases, SMPC visibility, and capture notices. */
public final class PeerNetworkTest {
    /** Prevents construction of this standalone test runner. */
    private PeerNetworkTest() {
    }

    /** Starts four local peers and exercises the protocol over XML-RPC. */
    public static void main(String[] args) throws Exception {
        int[] ports = reservePorts();
        List<PlayerEndpoint> endpoints = new ArrayList<>();
        List<GameState> states = new ArrayList<>();
        List<Game> games = new ArrayList<>();
        List<PeerNetwork> networks = new ArrayList<>();
        for (int player = 1; player <= 4; player++) {
            endpoints.add(new PlayerEndpoint(player, "127.0.0.1", ports[player - 1]));
            GameState state = new GameState(player);
            states.add(state);
            games.add(new Game(player, state, false));
        }

        try {
            for (int player = 1; player <= 4; player++) {
                PeerNetwork network = new PeerNetwork(endpoints.get(player - 1), endpoints,
                        states.get(player - 1), games.get(player - 1), false);
                networks.add(network);
                network.start();
            }
            networks.get(0).awaitAllPeers();

            GamePhase phase = states.get(0).currentPhase();
            check(networks.get(0).awaitPhaseReady(phase), "peers agree on the first move phase");
            networks.get(0).broadcastPhaseEnded(phase, false);
            states.get(0).completeLocalPhase(phase);

            runVisibilityPhase(1, states, games, networks);
            String firstVisibility = states.get(0).visibilityFor(1);
            check(firstVisibility != null && firstVisibility.length() == 100,
                    "observer reconstructs a 100-square visibility bitmap");
            check(states.get(1).visibilityFor(1) == null && states.get(2).visibilityFor(1) == null
                            && states.get(3).visibilityFor(1) == null,
                    "only the observer records the clear visibility bitmap");
            check(games.get(0).renderCurrentView().contains("1K"),
                    "observer builds its rendered board from returned identity shares");

            for (int actor = 2; actor <= 4; actor++) {
                completeWithoutVisibility(actor, states, networks);
            }
            for (GameState state : states) {
                check(state.currentPhase().index() == 5, "all peers progress to player 2's move phase");
            }

            networks.get(1).notifyPieceTaken(1, "P1-P1");
            check(games.get(0).visibilityInput(1)[8 * Board.SIZE + 3] == 0,
                    "a direct capture notice removes the victim-owned piece from its private board");
            networks.get(1).notifyPieceTaken(1, "P1-K");
            check(states.get(0).isEliminated(1), "private king-capture notice eliminates its owner");
            check(!hasOccupiedTile(games.get(0).visibilityInput(1)),
                    "eliminated player's private board has no occupied tiles");
            check(!games.get(0).renderCurrentView().contains("1K"),
                    "victim removes its captured king from the local rendered board");
            networks.get(1).notifyPieceTaken(3, "P3-K");
            networks.get(1).notifyPieceTaken(4, "P4-K");
            GamePhase playerTwoMove = states.get(1).currentPhase();
            check(networks.get(1).awaitPhaseReady(playerTwoMove), "peers accept the capture move phase");
            networks.get(1).broadcastPhaseEnded(playerTwoMove, false);
            states.get(1).completeLocalPhase(playerTwoMove);
            runVisibilityPhase(1, states, games, networks);
            for (GameState state : states) {
                check(state.isGameOver(), "the SMPC terminal bit ends the game for every peer");
            }
            System.out.println("PeerNetworkTest: four-peer XML-RPC checks passed.");
        } finally {
            for (PeerNetwork network : networks) network.close();
        }
    }

    /** Runs one observer's SMPC phase and advances all peers to the next slot. */
    private static void runVisibilityPhase(int actor, List<GameState> states,
                                           List<Game> games, List<PeerNetwork> networks) throws Exception {
        int actorIndex = actor - 1;
        GamePhase phase = states.get(actorIndex).currentPhase();
        check(phase.type() == GamePhase.Type.VISIBILITY && phase.actor() == actor,
                "visibility phases occur in player order");
        check(networks.get(actorIndex).awaitPhaseReady(phase), "all peers are ready for the visibility phase");
        var result = networks.get(actorIndex).calculateVisibilitySmpc(phase);
        games.get(actorIndex).recordLocalVisibility(result);
        if (result.gameOver()) states.get(actorIndex).markGameOver();
        if (actor == 1) {
            Object unauthorizedShare = networks.get(1).callPeer(networks.get(1).endpoint(1),
                    "peer.visibilityOutputShare", phase.round(), phase.index(), actor, 2);
            check(Boolean.FALSE.equals(unauthorizedShare),
                    "a non-observer cannot request the clear output share");
        }
        networks.get(actorIndex).broadcastPhaseEnded(phase, states.get(actorIndex).isGameOver());
        states.get(actorIndex).completeLocalPhase(phase);
    }

    /** Advances a visibility slot without SMPC, for phase-order setup. */
    private static void completeWithoutVisibility(int actor, List<GameState> states,
                                                  List<PeerNetwork> networks) throws Exception {
        int actorIndex = actor - 1;
        GamePhase phase = states.get(actorIndex).currentPhase();
        check(phase.type() == GamePhase.Type.VISIBILITY && phase.actor() == actor,
                "visibility phases occur in player order");
        check(networks.get(actorIndex).awaitPhaseReady(phase), "all peers are ready for the visibility phase");
        networks.get(actorIndex).broadcastPhaseEnded(phase, false);
        states.get(actorIndex).completeLocalPhase(phase);
    }

    /** Reserves four ephemeral ports for the local peers. */
    private static int[] reservePorts() throws IOException {
        List<ServerSocket> sockets = new ArrayList<>();
        int[] ports = new int[4];
        try {
            for (int index = 0; index < ports.length; index++) {
                ServerSocket socket = new ServerSocket(0);
                sockets.add(socket);
                ports[index] = socket.getLocalPort();
            }
        } finally {
            for (ServerSocket socket : sockets) socket.close();
        }
        return ports;
    }

    /** Checks whether one of the occupancy entries in an owner input is set. */
    private static boolean hasOccupiedTile(int[] visibilityInput) {
        for (int tile = 0; tile < Board.SIZE * Board.SIZE; tile++) {
            if (visibilityInput[tile] != 0) return true;
        }
        return false;
    }

    /** Throws an assertion error when a described condition is false. */
    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
