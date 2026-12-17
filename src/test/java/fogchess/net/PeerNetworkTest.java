package fogchess.net;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;

import java.io.IOException;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.List;

public final class PeerNetworkTest {
    private PeerNetworkTest() {
    }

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
            networks.get(0).broadcastPhaseEnded(phase);
            states.get(0).completeLocalPhase(phase);

            for (int actor = 1; actor <= 4; actor++) {
                runVisibilityPhase(actor, states, games, networks);
            }
            String firstVisibility = states.get(0).visibilityFor(1);
            for (GameState state : states) {
                check(firstVisibility.equals(state.visibilityFor(1)), "all peers record player 1's visibility bitmap");
                check(state.currentPhase().index() == 5, "all peers progress to player 2's move phase");
            }
            check(games.get(0).renderCurrentView().contains("2R"),
                    "visibility requester builds its view using pieces returned by peers");

            networks.get(1).notifyPieceTaken(1, "P1-K");
            check(states.get(0).isEliminated(1), "private king-capture notice eliminates its owner");
            check(games.get(0).calculateVisibility()[0][0] == false,
                    "eliminated player's local board no longer contributes visibility");
            System.out.println("PeerNetworkTest: four-peer XML-RPC checks passed.");
        } finally {
            for (PeerNetwork network : networks) network.close();
        }
    }

    private static void runVisibilityPhase(int actor, List<GameState> states,
                                           List<Game> games, List<PeerNetwork> networks) throws Exception {
        int actorIndex = actor - 1;
        GamePhase phase = states.get(actorIndex).currentPhase();
        check(phase.type() == GamePhase.Type.VISIBILITY && phase.actor() == actor,
                "visibility phases occur in player order");
        check(networks.get(actorIndex).awaitPhaseReady(phase), "all peers are ready for the visibility phase");
        boolean[][] bitmap = actor == 1 ? fullyVisibleMask() : games.get(actorIndex).calculateVisibility();
        var returnedPieces = networks.get(actorIndex).publishVisibility(phase, GameState.encodeBitmap(bitmap));
        games.get(actorIndex).recordLocalVisibility(states.get(actorIndex).round(), bitmap, returnedPieces);
        networks.get(actorIndex).broadcastPhaseEnded(phase);
        states.get(actorIndex).completeLocalPhase(phase);
    }

    private static boolean[][] fullyVisibleMask() {
        boolean[][] mask = new boolean[10][10];
        for (boolean[] row : mask) java.util.Arrays.fill(row, true);
        return mask;
    }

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

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
