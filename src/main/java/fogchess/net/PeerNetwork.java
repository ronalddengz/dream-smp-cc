package fogchess.net;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;
import fogchess.game.VisibilityResult;
import fogchess.smpc.VisibilitySmpc;
import org.apache.xmlrpc.XmlRpcException;
import org.apache.xmlrpc.client.XmlRpcClient;
import org.apache.xmlrpc.client.XmlRpcClientConfigImpl;

import java.io.IOException;
import java.net.URL;
import java.util.List;

/** XML-RPC transport and serialized coordinator for one peer's game and SMPC actions. */
public final class PeerNetwork implements AutoCloseable {
    private final PlayerEndpoint self;
    private final List<PlayerEndpoint> endpoints;
    private final boolean verbose;
    private final XmlRpcServer server;
    private final VisibilitySmpc visibilitySmpc;

    /** Creates a server and protocol adapters for one player. */
    public PeerNetwork(PlayerEndpoint self, List<PlayerEndpoint> endpoints, GameState state,
                       Game game, boolean verbose) {
        this.self = self;
        this.endpoints = List.copyOf(endpoints);
        validateEndpoints(self, this.endpoints);
        this.verbose = verbose;
        this.visibilitySmpc = new VisibilitySmpc(self.player(), game, state, this, verbose);
        PeerRpcHandler handler = new PeerRpcHandler(self.player(), state, game, verbose);
        handler.attachNetwork(this);
        this.server = new XmlRpcServer(handler);
        game.attachNetwork(this);
    }

    /** Starts this player's XML-RPC listener on its configured port. */
    public void start() throws IOException, XmlRpcException {
        server.start(self.port());
        log("XML-RPC server started on port " + self.port());
    }

    /** Retries sequential pings until all three remote players respond. */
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

    /** Checks whether every peer is at the requested phase slot. */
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

    /** Runs the visibility circuit for this process's observer phase. */
    public VisibilityResult calculateVisibilitySmpc(GamePhase phase) throws Exception {
        return visibilitySmpc.calculate(phase);
    }

    /** Notifies each peer that a phase ended and shares the public terminal bit. */
    public void broadcastPhaseEnded(GamePhase phase, boolean gameOver) throws InterruptedException {
        while (true) {
            boolean acknowledgedByAll = true;
            for (PlayerEndpoint endpoint : peers()) {
                try {
                    Object response = call(endpoint, "peer.phaseEnded", phase.round(), phase.index(),
                            phase.actor(), phase.type().name(), gameOver);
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

    /** Sends the captured victim-owned piece ID directly to that piece's owner. */
    public void notifyPieceTaken(int victim, String pieceId) {
        if (victim < 1 || victim > 4 || victim == self.player()) {
            throw new IllegalArgumentException("Capture victim must be another player.");
        }
        PlayerEndpoint endpoint = endpoints.get(victim - 1);
        while (true) {
            Object response;
            try {
                response = call(endpoint, "peer.pieceTaken", pieceId);
            } catch (Exception exception) {
                log("Private capture notice to player " + victim + " failed: " + exception.getMessage());
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("Interrupted while waiting for capture acknowledgement.", interrupted);
                }
                continue;
            }
            if (Boolean.TRUE.equals(response)) return;
            throw new IllegalStateException("The victim rejected the capture notice for " + pieceId);
        }
    }

    /** Stops the local XML-RPC server. */
    @Override
    public void close() {
        log("Closing the local XML-RPC server.");
        server.close();
    }

    /** Performs one synchronous XML-RPC call to an endpoint. */
    private Object call(PlayerEndpoint endpoint, String method, Object... parameters) throws Exception {
        XmlRpcClientConfigImpl config = new XmlRpcClientConfigImpl();
        config.setServerURL(new URL(endpoint.url()));
        config.setConnectionTimeout(5000);
        config.setReplyTimeout(120000);
        XmlRpcClient client = new XmlRpcClient();
        client.setConfig(config);
        return client.execute(method, parameters);
    }

    /** Performs a synchronous peer call for the SMPC coordinator. */
    public Object callPeer(PlayerEndpoint endpoint, String method, Object... parameters) throws Exception {
        return call(endpoint, method, parameters);
    }

    /** Returns the configured endpoint for a player number. */
    public PlayerEndpoint endpoint(int player) {
        if (player < 1 || player > 4) throw new IllegalArgumentException("There are exactly four players.");
        return endpoints.get(player - 1);
    }

    /** Returns this process's three peer endpoints in player-number order. */
    public List<PlayerEndpoint> peerEndpoints() {
        return peers();
    }

    /** Creates this owner's shares and sends them to the other peers. */
    boolean prepareLocalVisibilityInputs(int round, int phaseIndex, int observer) throws Exception {
        visibilitySmpc.prepareAndDistribute(round, phaseIndex, observer);
        return true;
    }

    /** Stores one owner's input shares for a visibility session. */
    boolean storeVisibilityInput(int round, int phaseIndex, int observer, int owner, String payload) {
        return visibilitySmpc.storeInputShares(round, phaseIndex, observer, owner, payload);
    }

    /** Processes one multiplication layer and sends degree-reduced shares to peers. */
    boolean processVisibilityLayer(int round, int phaseIndex, int observer, int layer) throws Exception {
        visibilitySmpc.processLayer(round, phaseIndex, observer, layer);
        return true;
    }

    /** Stores one participant's reshares for a multiplication layer. */
    boolean storeVisibilityReduction(int round, int phaseIndex, int observer,
                                     int owner, int layer, String payload) {
        return visibilitySmpc.storeReductionShares(round, phaseIndex, observer, owner, layer, payload);
    }

    /** Returns this participant's final output share for the active observer session. */
    public String visibilityOutputShare(int round, int phaseIndex, int observer, int requester) {
        return visibilitySmpc.outputShare(round, phaseIndex, observer, requester);
    }

    /** Drops cached input and circuit data after the visibility phase ends. */
    public void clearVisibilitySession(GamePhase phase) {
        visibilitySmpc.clear(phase.round(), phase.index(), phase.actor());
    }

    /** Returns configured endpoints other than the local player. */
    private List<PlayerEndpoint> peers() {
        return endpoints.stream().filter(endpoint -> endpoint.player() != self.player()).toList();
    }

    /** Writes a network diagnostic when verbose output is enabled. */
    private void log(String message) {
        if (verbose) System.out.println("[debug P" + self.player() + "] network: " + message);
    }

    /** Enforces a four-entry, player-number-ordered endpoint list. */
    private static void validateEndpoints(PlayerEndpoint self, List<PlayerEndpoint> endpoints) {
        if (endpoints.size() != 4 || !self.equals(endpoints.get(self.player() - 1))) {
            throw new IllegalArgumentException("Endpoints must list all four players in player-number order.");
        }
        for (int index = 0; index < endpoints.size(); index++) {
            if (endpoints.get(index).player() != index + 1) {
                throw new IllegalArgumentException("Endpoints must list all four players in player-number order.");
            }
        }
    }
}
