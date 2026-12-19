package fogchess.smpc;

import fogchess.game.Board;
import fogchess.game.PieceIdentity;

import java.util.ArrayList;
import java.util.List;

/** Public circuit description; all wire values remain private Shamir shares. */
final class VisibilityCircuit {
    /** Prime field used for all Shamir shares and circuit arithmetic. */
    static final int PRIME = 65521;
    /** Number of participants in the game. */
    static final int PLAYER_COUNT = 4;
    /** Number of board squares. */
    static final int TILE_COUNT = Board.SIZE * Board.SIZE;
    /** Stable piece identity slots used by the input and output vectors. */
    static final int IDENTITY_COUNT = PieceIdentity.values().length;
    /** Visibility bits, visible piece identity bits, and one public terminal bit. */
    static final int OUTPUT_COUNT = TILE_COUNT + PLAYER_COUNT * IDENTITY_COUNT * TILE_COUNT + 1;

    private final List<Integer> wires = new ArrayList<>();
    private final List<Step> steps = new ArrayList<>();
    private final List<LinearOperation> pendingLinear = new ArrayList<>();
    private int plannedWireCount;
    private int nextStep;
    private int nextLayer;
    private int[] visibilityOutputs;
    private int[] identityOutputs;
    private int gameOverOutput;

    /** Builds the deterministic circuit using one local Shamir share vector per owner. */
    VisibilityCircuit(int observer, int[][] ownerShares) {
        if (observer < 1 || observer > PLAYER_COUNT) {
            throw new IllegalArgumentException("There are exactly four observers.");
        }
        int[] occupancy = new int[PLAYER_COUNT * TILE_COUNT];
        int[][] identities = new int[PLAYER_COUNT][IDENTITY_COUNT * TILE_COUNT];
        int[] moves = new int[TILE_COUNT * TILE_COUNT];

        for (int owner = 1; owner <= PLAYER_COUNT; owner++) {
            int expectedLength = TILE_COUNT + IDENTITY_COUNT * TILE_COUNT + (owner == observer ? TILE_COUNT * TILE_COUNT : 0);
            if (ownerShares[owner - 1] == null || ownerShares[owner - 1].length != expectedLength) {
                throw new IllegalStateException("Missing visibility inputs for player " + owner);
            }
            int base = wires.size();
            for (int value : ownerShares[owner - 1]) wires.add(value);
            for (int tile = 0; tile < TILE_COUNT; tile++) occupancy[(owner - 1) * TILE_COUNT + tile] = base + tile;
            for (int identity = 0; identity < IDENTITY_COUNT; identity++) {
                for (int tile = 0; tile < TILE_COUNT; tile++) {
                    identities[owner - 1][identity * TILE_COUNT + tile]
                            = base + TILE_COUNT + identity * TILE_COUNT + tile;
                }
            }
            if (owner == observer) {
                for (int index = 0; index < moves.length; index++) {
                    moves[index] = base + TILE_COUNT + IDENTITY_COUNT * TILE_COUNT + index;
                }
            }
        }
        plannedWireCount = wires.size();
        int one = appendPublic(1);

        int[] totalOccupancy = new int[TILE_COUNT];
        int[] empty = new int[TILE_COUNT];
        for (int tile = 0; tile < TILE_COUNT; tile++) {
            int[] owners = new int[PLAYER_COUNT];
            int[] coefficients = new int[PLAYER_COUNT];
            for (int owner = 0; owner < PLAYER_COUNT; owner++) {
                owners[owner] = occupancy[owner * TILE_COUNT + tile];
                coefficients[owner] = 1;
            }
            totalOccupancy[tile] = addLinear(0, owners, coefficients);
            empty[tile] = addLinear(1, new int[]{totalOccupancy[tile]}, new int[]{-1});
        }

        // Precompute the shared product of empty intermediate squares for every aligned ray.
        int[][] clearLine = new int[TILE_COUNT][TILE_COUNT];
        List<PathProduct> paths = new ArrayList<>();
        int longestPath = 0;
        for (int source = 0; source < TILE_COUNT; source++) {
            for (int target = 0; target < TILE_COUNT; target++) {
                int[] intermediate = intermediateTiles(source, target);
                if (intermediate.length == 0) {
                    clearLine[source][target] = one;
                } else if (intermediate.length == 1) {
                    clearLine[source][target] = empty[intermediate[0]];
                } else {
                    paths.add(new PathProduct(source, target, intermediate, empty[intermediate[0]]));
                    longestPath = Math.max(longestPath, intermediate.length);
                }
            }
        }
        for (int factor = 1; factor < longestPath; factor++) {
            List<GateInput> gates = new ArrayList<>();
            List<PathProduct> activePaths = new ArrayList<>();
            for (PathProduct path : paths) {
                if (path.intermediate.length > factor) {
                    gates.add(new GateInput(path.productWire, empty[path.intermediate[factor]]));
                    activePaths.add(path);
                }
            }
            int[] outputs = addMultiplicationLayer(gates);
            for (int index = 0; index < activePaths.size(); index++) {
                activePaths.get(index).productWire = outputs[index];
            }
        }
        for (PathProduct path : paths) clearLine[path.source][path.target] = path.productWire;

        // Bind each source's owner occupancy to that source's private movement map.
        int viewerBase = (observer - 1) * TILE_COUNT;
        List<GateInput> occupancyMoveGates = new ArrayList<>(TILE_COUNT * TILE_COUNT);
        for (int source = 0; source < TILE_COUNT; source++) {
            for (int target = 0; target < TILE_COUNT; target++) {
                occupancyMoveGates.add(new GateInput(occupancy[viewerBase + source], moves[source * TILE_COUNT + target]));
            }
        }
        int[] occupancyMove = addMultiplicationLayer(occupancyMoveGates);

        List<GateInput> blockerGates = new ArrayList<>(TILE_COUNT * TILE_COUNT);
        for (int source = 0; source < TILE_COUNT; source++) {
            for (int target = 0; target < TILE_COUNT; target++) {
                blockerGates.add(new GateInput(occupancyMove[source * TILE_COUNT + target], clearLine[source][target]));
            }
        }
        int[] contributions = addMultiplicationLayer(blockerGates);

        // Visibility is the OR across sources, expressed as one minus a product of complements.
        List<List<Integer>> sourceProducts = new ArrayList<>(TILE_COUNT);
        for (int target = 0; target < TILE_COUNT; target++) {
            List<Integer> products = new ArrayList<>(TILE_COUNT);
            for (int source = 0; source < TILE_COUNT; source++) {
                products.add(addLinear(1,
                        new int[]{contributions[source * TILE_COUNT + target]}, new int[]{-1}));
            }
            sourceProducts.add(products);
        }
        while (sourceProducts.get(0).size() > 1) {
            List<GateInput> gates = new ArrayList<>();
            List<List<Integer>> nextProducts = new ArrayList<>(TILE_COUNT);
            for (int target = 0; target < TILE_COUNT; target++) {
                List<Integer> current = sourceProducts.get(target);
                List<Integer> next = new ArrayList<>((current.size() + 1) / 2);
                for (int index = 0; index + 1 < current.size(); index += 2) {
                    gates.add(new GateInput(current.get(index), current.get(index + 1)));
                }
                if ((current.size() & 1) != 0) next.add(current.get(current.size() - 1));
                nextProducts.add(next);
            }
            int[] products = addMultiplicationLayer(gates);
            int outputIndex = 0;
            for (int target = 0; target < TILE_COUNT; target++) {
                List<Integer> current = sourceProducts.get(target);
                List<Integer> next = nextProducts.get(target);
                for (int index = 0; index + 1 < current.size(); index += 2) {
                    next.add(products[outputIndex++]);
                }
                next.sort(Integer::compareTo);
            }
            sourceProducts = nextProducts;
        }

        visibilityOutputs = new int[TILE_COUNT];
        for (int tile = 0; tile < TILE_COUNT; tile++) {
            visibilityOutputs[tile] = addLinear(1,
                    new int[]{sourceProducts.get(tile).get(0)}, new int[]{-1});
        }

        // Mask every owner/identity/location bit by the resulting visibility bit.
        List<GateInput> visibleIdentityGates = new ArrayList<>(OUTPUT_COUNT - TILE_COUNT - 1);
        for (int owner = 0; owner < PLAYER_COUNT; owner++) {
            for (int identity = 0; identity < IDENTITY_COUNT; identity++) {
                for (int tile = 0; tile < TILE_COUNT; tile++) {
                    visibleIdentityGates.add(new GateInput(visibilityOutputs[tile], identities[owner][identity * TILE_COUNT + tile]));
                }
            }
        }
        identityOutputs = addMultiplicationLayer(visibleIdentityGates);
        // Reveal only whether at most one king remains; do not reveal the surviving player.
        int[] kingAlive = new int[PLAYER_COUNT];
        for (int owner = 0; owner < PLAYER_COUNT; owner++) {
            int[] kingTiles = new int[TILE_COUNT];
            int[] coefficients = new int[TILE_COUNT];
            for (int tile = 0; tile < TILE_COUNT; tile++) {
                kingTiles[tile] = identities[owner][TILE_COUNT + tile];
                coefficients[tile] = 1;
            }
            kingAlive[owner] = addLinear(0, kingTiles, coefficients);
        }

        List<GateInput> alivePairGates = new ArrayList<>(6);
        for (int first = 0; first < PLAYER_COUNT; first++) {
            for (int second = first + 1; second < PLAYER_COUNT; second++) {
                alivePairGates.add(new GateInput(kingAlive[first], kingAlive[second]));
            }
        }
        int[] alivePairs = addMultiplicationLayer(alivePairGates);
        List<Integer> atMostOneSurvivor = new ArrayList<>(alivePairs.length);
        for (int alivePair : alivePairs) {
            atMostOneSurvivor.add(addLinear(1, new int[]{alivePair}, new int[]{-1}));
        }
        while (atMostOneSurvivor.size() > 1) {
            List<GateInput> gates = new ArrayList<>((atMostOneSurvivor.size() + 1) / 2);
            List<Integer> next = new ArrayList<>((atMostOneSurvivor.size() + 1) / 2);
            for (int index = 0; index + 1 < atMostOneSurvivor.size(); index += 2) {
                gates.add(new GateInput(atMostOneSurvivor.get(index), atMostOneSurvivor.get(index + 1)));
            }
            if ((atMostOneSurvivor.size() & 1) != 0) {
                next.add(atMostOneSurvivor.get(atMostOneSurvivor.size() - 1));
            }
            int[] products = addMultiplicationLayer(gates);
            for (int product : products) next.add(product);
            atMostOneSurvivor = next;
        }
        gameOverOutput = atMostOneSurvivor.get(0);
        flushLinear();
        if (identityOutputs.length != OUTPUT_COUNT - TILE_COUNT - 1) {
            throw new IllegalStateException("Invalid visibility circuit output layout.");
        }
    }

    /** Returns the index of the next circuit operation. */
    int nextStepIndex() {
        return nextStep;
    }

    /** Returns the number of scheduled linear and multiplication operations. */
    int stepCount() {
        return steps.size();
    }

    /** Reports whether the next scheduled operation is linear. */
    boolean nextStepIsLinear() {
        return steps.get(nextStep) instanceof LinearStep;
    }

    /** Returns the next multiplication layer's index. */
    int currentLayerIndex() {
        return ((MultiplicationStep) steps.get(nextStep)).index;
    }

    /** Returns the number of gates in a multiplication layer. */
    int gateCount(int layer) {
        return ((MultiplicationStep) steps.get(findLayerStep(layer))).gates.size();
    }

    /** Applies the next batch of local linear operations to this participant's shares. */
    void runNextLinearStep() {
        LinearStep step = (LinearStep) steps.get(nextStep++);
        for (LinearOperation operation : step.operations) {
            long value = operation.constant;
            for (int index = 0; index < operation.inputs.length; index++) {
                value += (long) operation.coefficients[index] * wires.get(operation.inputs[index]);
            }
            wires.add(mod(value));
        }
    }

    /** Applies pending linear operations before the requested multiplication layer. */
    void runLinearStepsUntilLayer(int layer) {
        while (nextStep < steps.size() && steps.get(nextStep) instanceof LinearStep) runNextLinearStep();
        if (nextStep >= steps.size() || currentLayerIndex() != layer) {
            throw new IllegalStateException("Peers are at different multiplication layers.");
        }
    }

    /** Multiplies this participant's two input shares for every gate in a layer. */
    int[] localProducts(int layer) {
        runLinearStepsUntilLayer(layer);
        MultiplicationStep step = (MultiplicationStep) steps.get(nextStep);
        int[] products = new int[step.gates.size()];
        for (int index = 0; index < products.length; index++) {
            Gate gate = step.gates.get(index);
            products[index] = (int) (((long) wires.get(gate.left) * wires.get(gate.right)) % PRIME);
        }
        return products;
    }

    /** Appends the degree-reduced result shares and advances past the completed layer. */
    void completeLayer(int layer, int[] reducedShares) {
        runLinearStepsUntilLayer(layer);
        MultiplicationStep step = (MultiplicationStep) steps.get(nextStep);
        if (reducedShares.length != step.gates.size()) throw new IllegalArgumentException("Bad reduction share count.");
        for (int index = 0; index < reducedShares.length; index++) {
            if (step.gates.get(index).output != wires.size()) {
                throw new IllegalStateException("Circuit wire order mismatch.");
            }
            wires.add(reducedShares[index]);
        }
        nextStep++;
    }

    /** Returns local shares for the observer outputs after the circuit is complete. */
    int[] outputShares() {
        while (nextStep < steps.size() && steps.get(nextStep) instanceof LinearStep) runNextLinearStep();
        if (nextStep != steps.size()) throw new IllegalStateException("Visibility circuit is incomplete.");
        int[] output = new int[OUTPUT_COUNT];
        for (int index = 0; index < TILE_COUNT; index++) output[index] = wires.get(visibilityOutputs[index]);
        for (int index = 0; index < identityOutputs.length; index++) {
            output[TILE_COUNT + index] = wires.get(identityOutputs[index]);
        }
        output[OUTPUT_COUNT - 1] = wires.get(gameOverOutput);
        return output;
    }

    /** Adds a public field constant as a circuit wire. */
    private int appendPublic(int value) {
        int wire = plannedWireCount++;
        wires.add(value);
        return wire;
    }

    /** Schedules a field-linear combination and returns its future wire index. */
    private int addLinear(int constant, int[] inputs, int[] coefficients) {
        int output = plannedWireCount++;
        pendingLinear.add(new LinearOperation(output, constant, inputs, coefficients));
        return output;
    }

    /** Schedules one parallel layer of secret multiplications. */
    private int[] addMultiplicationLayer(List<GateInput> inputs) {
        flushLinear();
        int layer = nextLayer++;
        int[] outputs = new int[inputs.size()];
        List<Gate> gates = new ArrayList<>(inputs.size());
        for (int index = 0; index < inputs.size(); index++) {
            GateInput input = inputs.get(index);
            int output = plannedWireCount++;
            outputs[index] = output;
            gates.add(new Gate(input.left, input.right, output));
        }
        steps.add(new MultiplicationStep(layer, gates));
        return outputs;
    }

    /** Closes the pending linear batch before a multiplication layer. */
    private void flushLinear() {
        if (pendingLinear.isEmpty()) return;
        steps.add(new LinearStep(List.copyOf(pendingLinear)));
        pendingLinear.clear();
    }

    /** Locates a multiplication layer by its stable layer number. */
    private int findLayerStep(int layer) {
        for (int index = 0; index < steps.size(); index++) {
            if (steps.get(index) instanceof MultiplicationStep multiplication && multiplication.index == layer) return index;
        }
        throw new IllegalArgumentException("Unknown multiplication layer " + layer);
    }

    /** Lists the strictly intermediate squares when two board squares align on a ray. */
    private int[] intermediateTiles(int source, int target) {
        int sourceRow = source / Board.SIZE;
        int sourceCol = source % Board.SIZE;
        int targetRow = target / Board.SIZE;
        int targetCol = target % Board.SIZE;
        int rowDelta = targetRow - sourceRow;
        int colDelta = targetCol - sourceCol;
        boolean aligned = rowDelta == 0 || colDelta == 0 || Math.abs(rowDelta) == Math.abs(colDelta);
        if (!aligned) return new int[0];
        int distance = Math.max(Math.abs(rowDelta), Math.abs(colDelta));
        if (distance <= 1) return new int[0];
        int rowStep = Integer.compare(rowDelta, 0);
        int colStep = Integer.compare(colDelta, 0);
        int[] intermediate = new int[distance - 1];
        for (int step = 1; step < distance; step++) {
            intermediate[step - 1] = (sourceRow + rowStep * step) * Board.SIZE + sourceCol + colStep * step;
        }
        return intermediate;
    }

    /** Reduces any integer into the circuit's prime field. */
    static int mod(long value) {
        long result = value % PRIME;
        return (int) (result < 0 ? result + PRIME : result);
    }

    /** One scheduled operation in the circuit. */
    private sealed interface Step permits LinearStep, MultiplicationStep {
    }

    /** A batch of operations that preserve the current Shamir degree. */
    private record LinearStep(List<LinearOperation> operations) implements Step {
    }

    /** A linear output wire, constant, and its input coefficients. */
    private record LinearOperation(int output, int constant, int[] inputs, int[] coefficients) {
    }

    /** A batch of gates that require BGW-style degree reduction. */
    private record MultiplicationStep(int index, List<Gate> gates) implements Step {
    }

    /** One multiplication gate and its output wire. */
    private record Gate(int left, int right, int output) {
    }

    /** The input wires for a multiplication gate before its output is assigned. */
    private record GateInput(int left, int right) {
    }

    /** Tracks the accumulating empty-square product for a source-to-target ray. */
    private static final class PathProduct {
        private final int source;
        private final int target;
        private final int[] intermediate;
        private int productWire;

        /** Creates a path product starting with the first intermediate square. */
        private PathProduct(int source, int target, int[] intermediate, int productWire) {
            this.source = source;
            this.target = target;
            this.intermediate = intermediate;
            this.productWire = productWire;
        }
    }
}
