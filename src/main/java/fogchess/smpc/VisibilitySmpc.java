package fogchess.smpc;

import fogchess.game.Board;
import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;
import fogchess.game.PieceIdentity;
import fogchess.game.VisibilityResult;
import fogchess.game.VisiblePiece;
import fogchess.net.PeerNetwork;
import fogchess.net.PlayerEndpoint;

import java.nio.ByteBuffer;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Runs the serialized four-peer Shamir input, BGW multiplication, and output protocol. */
public final class VisibilitySmpc {
    // Four evaluations of a degree-two product are enough to interpolate its value at zero.
    private static final int PRIME = VisibilityCircuit.PRIME;
    private static final SecureRandom RANDOM = new SecureRandom();
    /** Lagrange coefficients for evaluating a degree-at-most-two polynomial at zero from x=1..4. */
    private static final int[] DEGREE_REDUCTION_WEIGHTS = {4, PRIME - 6, 4, PRIME - 1};

    private final int localPlayer;
    private final Game game;
    private final GameState state;
    private final PeerNetwork network;
    private final boolean verbose;
    private final Map<PhaseKey, OwnerContribution> ownerContributions = new HashMap<>();
    private final Map<PhaseKey, Map<Integer, int[]>> inputsByOwner = new HashMap<>();
    private final Map<PhaseKey, CircuitSession> circuits = new HashMap<>();

    /** Creates the per-player SMPC state and links it to the game and RPC transport. */
    public VisibilitySmpc(int localPlayer, Game game, GameState state, PeerNetwork network, boolean verbose) {
        this.localPlayer = localPlayer;
        this.game = game;
        this.state = state;
        this.network = network;
        this.verbose = verbose;
    }

    /** Coordinates the active observer's visibility phase and reconstructs its permitted outputs. */
    public VisibilityResult calculate(GamePhase phase) throws Exception {
        if (phase.actor() != localPlayer || phase.type() != GamePhase.Type.VISIBILITY) {
            throw new IllegalArgumentException("Only the active observer can run this visibility calculation.");
        }
        log("Starting visibility SMPC for round " + phase.round() + ", phase " + phase.index());
        for (PlayerEndpoint peer : network.peerEndpoints()) {
            Object response = network.callPeer(peer, "peer.prepareVisibilityInputs",
                    phase.round(), phase.index(), phase.actor());
            if (!Boolean.TRUE.equals(response)) {
                throw new IllegalStateException("Player " + peer.player() + " rejected the visibility protocol start.");
            }
        }
        prepareAndDistribute(phase.round(), phase.index(), phase.actor());
        PhaseKey key = new PhaseKey(phase.round(), phase.index(), phase.actor());

        while (true) {
            int layer;
            synchronized (this) {
                CircuitSession session = requireCircuit(key);
                if (session.circuit.nextStepIndex() == session.circuit.stepCount()) break;
                if (session.circuit.nextStepIsLinear()) {
                    session.circuit.runNextLinearStep();
                    continue;
                }
                layer = session.circuit.currentLayerIndex();
            }
            log("Running multiplication layer " + layer);
            for (PlayerEndpoint peer : network.peerEndpoints()) {
                Object response = network.callPeer(peer, "peer.processVisibilityLayer",
                        phase.round(), phase.index(), phase.actor(), layer);
                if (!Boolean.TRUE.equals(response)) {
                    throw new IllegalStateException("Player " + peer.player() + " rejected multiplication layer " + layer);
                }
            }
            processLayer(phase.round(), phase.index(), phase.actor(), layer);
        }

        int reconstructionPeer = phase.actor() % 4 + 1;
        PlayerEndpoint peer = network.endpoint(reconstructionPeer);
        Object encodedShare = network.callPeer(peer, "peer.visibilityOutputShare",
                phase.round(), phase.index(), phase.actor(), phase.actor());
        if (!(encodedShare instanceof String share)) {
            throw new IllegalStateException("Peer returned an invalid visibility output share.");
        }
        VisibilityResult result = reconstruct(phase.round(), phase.index(), phase.actor(), reconstructionPeer, share);
        log("Reconstructed " + countVisible(result.bitmap()) + " visible squares and " + result.pieces().size()
                + " visible pieces; gameOver=" + result.gameOver());
        return result;
    }

    /** Generates this owner's Shamir input shares and sends one share to each remote peer. */
    public void prepareAndDistribute(int round, int phaseIndex, int observer) throws Exception {
        PhaseKey key = new PhaseKey(round, phaseIndex, observer);
        OwnerContribution contribution;
        synchronized (this) {
            contribution = ownerContributions.get(key);
            if (contribution == null) {
                // Each secret bit gets an independent random degree-one polynomial.
                int[] secrets = game.visibilityInput(observer);
                int[][] shares = shareAtAllPlayers(secrets);
                String[] encoded = new String[4];
                for (int player = 1; player <= 4; player++) encoded[player - 1] = encode(shares[player - 1]);
                contribution = new OwnerContribution(encoded);
                ownerContributions.put(key, contribution);
                inputsByOwner.computeIfAbsent(key, ignored -> new HashMap<>())
                        .put(localPlayer, shares[localPlayer - 1]);
                log("Shared " + secrets.length + " private visibility input bits for observer P" + observer);
            }
        }

        for (PlayerEndpoint peer : network.peerEndpoints()) {
            Object response = network.callPeer(peer, "peer.storeVisibilityInput", round, phaseIndex,
                    observer, localPlayer, contribution.encodedByPlayer[peer.player() - 1]);
            if (!Boolean.TRUE.equals(response)) {
                throw new IllegalStateException("Player " + peer.player() + " rejected visibility input shares.");
            }
        }
    }

    /** Decodes and stores one owner's share vector for the named observer phase. */
    public synchronized boolean storeInputShares(int round, int phaseIndex, int observer,
                                                 int owner, String encodedShares) {
        if (!validPhase(round, phaseIndex, observer) || owner < 1 || owner > 4 || owner == localPlayer) return false;
        int expectedLength = inputLength(owner, observer);
        int[] shares;
        try {
            shares = decode(encodedShares, expectedLength);
        } catch (RuntimeException exception) {
            return false;
        }
        Map<Integer, int[]> inputs = inputsByOwner.computeIfAbsent(new PhaseKey(round, phaseIndex, observer),
                ignored -> new HashMap<>());
        int[] previous = inputs.putIfAbsent(owner, shares);
        return previous == null || Arrays.equals(previous, shares);
    }

    /** Multiplies local shares for a layer, resharing products to all four participants. */
    public void processLayer(int round, int phaseIndex, int observer, int layer) throws Exception {
        PhaseKey key = new PhaseKey(round, phaseIndex, observer);
        CircuitSession session;
        int[] ownReductionShares;
        Map<Integer, String> outgoing;
        synchronized (this) {
            session = requireCircuit(key);
            outgoing = session.outgoingByLayer.get(layer);
            if (outgoing == null) {
                // Reshare each local product so weighted shares reduce the degree back to one.
                int[] products = session.circuit.localProducts(layer);
                int[] slopes = new int[products.length];
                for (int index = 0; index < slopes.length; index++) slopes[index] = RANDOM.nextInt(PRIME);
                outgoing = new LinkedHashMap<>();
                for (int recipient = 1; recipient <= 4; recipient++) {
                    int[] recipientShares = new int[products.length];
                    for (int index = 0; index < products.length; index++) {
                        recipientShares[index] = VisibilityCircuit.mod(products[index] + (long) slopes[index] * recipient);
                    }
                    outgoing.put(recipient, encode(recipientShares));
                }
                session.outgoingByLayer.put(layer, outgoing);
            }
            ownReductionShares = decode(outgoing.get(localPlayer), session.circuit.gateCount(layer));
        }

        acceptReductionShares(round, phaseIndex, observer, localPlayer, layer, ownReductionShares);
        log("Reshared " + ownReductionShares.length + " local products in multiplication layer " + layer);
        for (PlayerEndpoint peer : network.peerEndpoints()) {
            Object response = network.callPeer(peer, "peer.storeVisibilityReduction", round, phaseIndex,
                    observer, localPlayer, layer, outgoing.get(peer.player()));
            if (!Boolean.TRUE.equals(response)) {
                throw new IllegalStateException("Player " + peer.player() + " rejected multiplication shares.");
            }
        }
    }

    /** Accepts a peer's degree-one reshares for a multiplication layer. */
    public synchronized boolean storeReductionShares(int round, int phaseIndex, int observer,
                                                     int owner, int layer, String encodedShares) {
        if (!validPhase(round, phaseIndex, observer) || owner < 1 || owner > 4 || owner == localPlayer) return false;
        try {
            int[] shares = decode(encodedShares,
                    requireCircuit(new PhaseKey(round, phaseIndex, observer)).circuit.gateCount(layer));
            return acceptReductionShares(round, phaseIndex, observer, owner, layer, shares);
        } catch (RuntimeException exception) {
            return false;
        }
    }

    /** Encodes this participant's completed output share for the requesting observer. */
    public synchronized String outputShare(int round, int phaseIndex, int observer, int requester) {
        if (requester != observer || requester == localPlayer || !validPhase(round, phaseIndex, observer)) {
            throw new IllegalArgumentException("Only the observer may request an output share.");
        }
        return encode(requireCircuit(new PhaseKey(round, phaseIndex, observer)).circuit.outputShares());
    }

    /** Reconstructs visibility, visible piece identities, and the shared terminal bit. */
    public VisibilityResult reconstruct(int round, int phaseIndex, int observer,
                                        int otherPlayer, String otherShare) {
        PhaseKey key = new PhaseKey(round, phaseIndex, observer);
        int[] local;
        synchronized (this) {
            if (localPlayer != observer || otherPlayer == observer || otherPlayer < 1 || otherPlayer > 4) {
                throw new IllegalArgumentException("Invalid visibility output recipients.");
            }
            local = requireCircuit(key).circuit.outputShares();
        }
        int[] remote = decode(otherShare, VisibilityCircuit.OUTPUT_COUNT);
        int x1 = localPlayer;
        int x2 = otherPlayer;
        // Two evaluations reconstruct each degree-one output, and only the observer calls this method.
        int inverse = inverse(VisibilityCircuit.mod(x2 - x1));
        boolean[][] bitmap = new boolean[Board.SIZE][Board.SIZE];
        int[] clearOutput = new int[VisibilityCircuit.OUTPUT_COUNT];
        for (int index = 0; index < clearOutput.length; index++) {
            clearOutput[index] = VisibilityCircuit.mod((long) (x2 * local[index] - x1 * remote[index]) * inverse);
            if (clearOutput[index] != 0 && clearOutput[index] != 1) {
                throw new IllegalStateException("SMPC reconstructed a non-binary output.");
            }
        }
        for (int tile = 0; tile < Board.SIZE * Board.SIZE; tile++) {
            bitmap[tile / Board.SIZE][tile % Board.SIZE] = clearOutput[tile] == 1;
        }

        VisiblePiece[] pieceAt = new VisiblePiece[Board.SIZE * Board.SIZE];
        int offset = Board.SIZE * Board.SIZE;
        PieceIdentity[] identities = PieceIdentity.values();
        for (int owner = 1; owner <= 4; owner++) {
            for (int identity = 0; identity < identities.length; identity++) {
                for (int tile = 0; tile < Board.SIZE * Board.SIZE; tile++) {
                    int outputIndex = offset + ((owner - 1) * identities.length + identity)
                            * Board.SIZE * Board.SIZE + tile;
                    if (clearOutput[outputIndex] == 1) {
                        if (!bitmap[tile / Board.SIZE][tile % Board.SIZE] || pieceAt[tile] != null) {
                            throw new IllegalStateException("SMPC returned inconsistent visible piece locations.");
                        }
                        pieceAt[tile] = new VisiblePiece(owner, "P" + owner + "-" + identities[identity].idSuffix(),
                                identities[identity].initial(), tile / Board.SIZE, tile % Board.SIZE);
                    }
                }
            }
        }
        return new VisibilityResult(bitmap, Arrays.stream(pieceAt).filter(piece -> piece != null).toList(),
                clearOutput[VisibilityCircuit.OUTPUT_COUNT - 1] == 1);
    }

    /** Removes all cached inputs and circuit shares for a finished phase. */
    public synchronized void clear(int round, int phaseIndex, int observer) {
        PhaseKey key = new PhaseKey(round, phaseIndex, observer);
        ownerContributions.remove(key);
        inputsByOwner.remove(key);
        circuits.remove(key);
    }

    /** Stores a participant's reduction shares and finalizes a layer once all four arrive. */
    private synchronized boolean acceptReductionShares(int round, int phaseIndex, int observer,
                                                       int owner, int layer, int[] shares) {
        PhaseKey key = new PhaseKey(round, phaseIndex, observer);
        CircuitSession session = requireCircuit(key);
        session.circuit.runLinearStepsUntilLayer(layer);
        Map<Integer, int[]> byOwner = session.reductionShares.computeIfAbsent(layer, ignored -> new HashMap<>());
        int[] previous = byOwner.putIfAbsent(owner, shares);
        if (previous != null && !Arrays.equals(previous, shares)) return false;
        if (byOwner.size() == 4 && !session.finalizedLayers.contains(layer)) {
            int gateCount = session.circuit.gateCount(layer);
            int[] reduced = new int[gateCount];
            for (int gate = 0; gate < gateCount; gate++) {
                long sum = 0;
                for (int participant = 1; participant <= 4; participant++) {
                    sum += (long) DEGREE_REDUCTION_WEIGHTS[participant - 1] * byOwner.get(participant)[gate];
                }
                reduced[gate] = VisibilityCircuit.mod(sum);
            }
            session.circuit.completeLayer(layer, reduced);
            session.finalizedLayers.add(layer);
            session.reductionShares.remove(layer);
            log("Reduced multiplication layer " + layer + " across all four peers");
        }
        return true;
    }

    /** Builds this peer's deterministic circuit after all four input vectors are present. */
    private synchronized CircuitSession requireCircuit(PhaseKey key) {
        CircuitSession existing = circuits.get(key);
        if (existing != null) return existing;
        Map<Integer, int[]> inputs = inputsByOwner.get(key);
        if (inputs == null || inputs.size() != 4) {
            throw new IllegalStateException("Visibility input shares from all players have not arrived.");
        }
        int[][] ordered = new int[4][];
        for (int owner = 1; owner <= 4; owner++) ordered[owner - 1] = inputs.get(owner);
        CircuitSession created = new CircuitSession(new VisibilityCircuit(key.observer, ordered));
        circuits.put(key, created);
        return created;
    }

    /** Checks that the named slot is the currently active observer's visibility phase. */
    private boolean validPhase(int round, int phaseIndex, int observer) {
        return observer >= 1 && observer <= 4
                && state.isPhaseReady(round, phaseIndex, observer, GamePhase.Type.VISIBILITY);
    }

    /** Evaluates independent random degree-one polynomials at the four player coordinates. */
    private int[][] shareAtAllPlayers(int[] secrets) {
        int[][] shares = new int[4][secrets.length];
        for (int index = 0; index < secrets.length; index++) {
            int slope = RANDOM.nextInt(PRIME);
            for (int participant = 1; participant <= 4; participant++) {
                shares[participant - 1][index] = VisibilityCircuit.mod(secrets[index] + (long) slope * participant);
            }
        }
        return shares;
    }

    /** Returns the packed number of occupancy, identity, and observer movement shares. */
    private int inputLength(int owner, int observer) {
        return Board.SIZE * Board.SIZE + PieceIdentity.values().length * Board.SIZE * Board.SIZE
                + (owner == observer ? Board.SIZE * Board.SIZE * Board.SIZE * Board.SIZE : 0);
    }

    /** Decodes unsigned 16-bit field elements and validates the encoded vector length. */
    private int[] decode(String encoded, int expectedLength) {
        byte[] bytes = java.util.Base64.getDecoder().decode(encoded);
        if (bytes.length != expectedLength * 2) throw new IllegalArgumentException("Invalid share payload length.");
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        int[] values = new int[expectedLength];
        for (int index = 0; index < values.length; index++) {
            values[index] = Short.toUnsignedInt(buffer.getShort());
            if (values[index] >= PRIME) throw new IllegalArgumentException("Share is outside the field.");
        }
        return values;
    }

    /** Encodes field elements as unsigned 16-bit values in a Base64 string. */
    private String encode(int[] values) {
        ByteBuffer buffer = ByteBuffer.allocate(values.length * 2);
        for (int value : values) {
            if (value < 0 || value >= PRIME) throw new IllegalArgumentException("Share is outside the field.");
            buffer.putShort((short) value);
        }
        return java.util.Base64.getEncoder().encodeToString(buffer.array());
    }

    /** Computes a nonzero field element's multiplicative inverse with Fermat's theorem. */
    private int inverse(int value) {
        int result = 1;
        int base = value;
        int exponent = PRIME - 2;
        while (exponent > 0) {
            if ((exponent & 1) != 0) result = (int) ((long) result * base % PRIME);
            base = (int) ((long) base * base % PRIME);
            exponent >>= 1;
        }
        return result;
    }

    /** Counts set bits for observer-only verbose diagnostics. */
    private int countVisible(boolean[][] bitmap) {
        int count = 0;
        for (boolean[] row : bitmap) {
            for (boolean visible : row) if (visible) count++;
        }
        return count;
    }

    /** Prints an SMPC progress message only in verbose mode. */
    private void log(String message) {
        if (verbose) System.out.println("[debug P" + localPlayer + "] SMPC: " + message);
    }

    /** Identifies a visibility session by round, slot, and observer. */
    private record PhaseKey(int round, int phaseIndex, int observer) {
    }

    /** Stores the owner's encoded share payloads for reliable distribution. */
    private record OwnerContribution(String[] encodedByPlayer) {
    }

    /** Holds one party's circuit wires and multiplication-layer messages for a phase. */
    private static final class CircuitSession {
        private final VisibilityCircuit circuit;
        private final Map<Integer, Map<Integer, int[]>> reductionShares = new HashMap<>();
        private final Map<Integer, Map<Integer, String>> outgoingByLayer = new HashMap<>();
        private final java.util.Set<Integer> finalizedLayers = new java.util.HashSet<>();

        /** Creates an execution session around the public circuit description. */
        private CircuitSession(VisibilityCircuit circuit) {
            this.circuit = circuit;
        }
    }
}
