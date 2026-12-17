package fogchess.net;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;
import org.apache.xmlrpc.XmlRpcException;
import org.apache.xmlrpc.client.XmlRpcClient;
import org.apache.xmlrpc.client.XmlRpcClientConfigImpl;

import java.io.IOException;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PeerNetwork implements AutoCloseable {
    private final PlayerEndpoint self;
    private final List<PlayerEndpoint> endpoints;
    private final boolean verbose;
    private final XmlRpcServer server;

    public PeerNetwork(PlayerEndpoint self, List<PlayerEndpoint> endpoints, GameState state,
                       Game game, boolean verbose) {
        this.self = self;
        this.endpoints = endpoints;
        this.verbose = verbose;
        this.server = new XmlRpcServer(new PeerRpcHandler(self.player(), state, game, verbose));
        game.attachNetwork(this);
    }

    public void start() throws IOException, XmlRpcException {
        server.start(self.port());
        log("XML-RPC server started on port " + self.port());
    }

    public void awaitAllPeers() throws InterruptedException {
        boolean[] connected = new boolean[4];
        connected[self.player() - 1] = true;
        int connectedCount = 1;
        while (connectedCount < 4) {
            for (PlayerEndpoint endpoint : endpoints) {
                if (connected[endpoint.player() - 1]) continue;
                try {
                    Object response = call(endpoint, "peer.ping", self.player());
                    if (("pong:" + endpoint.player()).equals(response)) {
                        connected[endpoint.player() - 1] = true;
                        connectedCount++;
                        log("Connected to player " + endpoint.player() + " at " + endpoint.url());
                    }
                } catch (Exception exception) {
                    log("Waiting for player " + endpoint.player() + " at " + endpoint.url()
                            + " (" + exception.getMessage() + ")");
                }
            }
            if (connectedCount < 4) Thread.sleep(1000);
        }
    }

    public boolean awaitPhaseReady(GamePhase phase) {
        boolean ready = true;
        for (PlayerEndpoint endpoint : peers()) {
            try {
                Object response = call(endpoint, "peer.phaseReady", phase.round(), phase.index(),
                        phase.actor(), phase.type().name());
                ready &= Boolean.TRUE.equals(response);
            } catch (Exception exception) {
                ready = false;
                log("Phase readiness check failed for player " + endpoint.player() + ": " + exception.getMessage());
            }
        }
        return ready;
    }

    public Map<Integer, String> publishVisibility(GamePhase phase, String bitmap) throws InterruptedException {
        while (true) {
            boolean acknowledgedByAll = true;
            Map<Integer, String> returnedPieces = new LinkedHashMap<>();
            for (PlayerEndpoint endpoint : peers()) {
                try {
                    Object response = call(endpoint, "peer.visibilityQuery", phase.round(), phase.index(),
                            self.player(), bitmap);
                    if (response instanceof String pieces && !pieces.startsWith("!")) {
                        returnedPieces.put(endpoint.player(), pieces);
                    } else {
                        acknowledgedByAll = false;
                    }
                } catch (Exception exception) {
                    acknowledgedByAll = false;
                    log("Visibility query to player " + endpoint.player() + " failed: " + exception.getMessage());
                }
            }
            if (acknowledgedByAll) return returnedPieces;
            Thread.sleep(500);
        }
    }

    public void broadcastPhaseEnded(GamePhase phase) throws InterruptedException {
        while (true) {
            boolean acknowledgedByAll = true;
            for (PlayerEndpoint endpoint : peers()) {
                try {
                    Object response = call(endpoint, "peer.phaseEnded", phase.round(), phase.index(),
                            phase.actor(), phase.type().name());
                    acknowledgedByAll &= Boolean.TRUE.equals(response);
                } catch (Exception exception) {
                    acknowledgedByAll = false;
                    log("Phase notification to player " + endpoint.player() + " failed: " + exception.getMessage());
                }
            }
            if (acknowledgedByAll) return;
            Thread.sleep(500);
        }
    }

    /** Capture identity is sent privately to its owner; no square or move is disclosed. */
    public void notifyPieceTaken(int victim, String pieceId) {
        PlayerEndpoint endpoint = endpoints.get(victim - 1);
        while (true) {
            try {
                Object response = call(endpoint, "peer.pieceTaken", self.player(), pieceId);
                if (Boolean.TRUE.equals(response)) return;
                throw new IllegalStateException("The victim rejected the capture notice for " + pieceId);
            } catch (Exception exception) {
                log("Private capture notice to player " + victim + " failed: " + exception.getMessage());
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while waiting for capture acknowledgement.", interrupted);
                }
            }
        }
    }

    @Override
    public void close() {
        log("Closing XML-RPC server and peer connections.");
        server.close();
    }

    private Object call(PlayerEndpoint endpoint, String method, Object... parameters) throws Exception {
        XmlRpcClientConfigImpl config = new XmlRpcClientConfigImpl();
        config.setServerURL(new URL(endpoint.url()));
        config.setConnectionTimeout(1500);
        config.setReplyTimeout(3000);
        XmlRpcClient client = new XmlRpcClient();
        client.setConfig(config);
        return client.execute(method, parameters);
    }

    private List<PlayerEndpoint> peers() {
        return endpoints.stream().filter(endpoint -> endpoint.player() != self.player()).toList();
    }

    private void log(String message) {
        if (verbose) System.out.println("[debug P" + self.player() + "] network: " + message);
    }
}
