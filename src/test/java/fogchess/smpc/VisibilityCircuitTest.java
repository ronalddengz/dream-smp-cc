package fogchess.smpc;

import fogchess.game.Board;
import fogchess.game.Rook;

/** Standalone deterministic check for blockers and visible-identity masking. */
public final class VisibilityCircuitTest {
    /** Prevents construction of this standalone test runner. */
    private VisibilityCircuitTest() {
    }

    /** Evaluates a sample circuit with a rook ray blocked by another player's piece. */
    public static void main(String[] args) {
        int tileCount = VisibilityCircuit.TILE_COUNT;
        int identityCount = VisibilityCircuit.IDENTITY_COUNT;
        int baseInputLength = tileCount * (1 + identityCount);
        int[][] inputs = new int[4][];
        for (int owner = 1; owner <= 4; owner++) {
            inputs[owner - 1] = new int[baseInputLength + (owner == 1 ? tileCount * tileCount : 0)];
        }

        int rookSource = 9 * Board.SIZE + 4;
        int blocker = 6 * Board.SIZE + 4;
        int hidden = 2 * Board.SIZE;
        putIdentity(inputs[0], 90, 1);
        putIdentity(inputs[1], 60, 1);
        putIdentity(inputs[2], 10, 1);
        putIdentity(inputs[3], 0, 1);
        inputs[0][rookSource] = 1;
        inputs[0][tileCount + rookSource] = 1;
        inputs[1][blocker] = 1;
        inputs[1][tileCount + 4 * tileCount + blocker] = 1;
        inputs[2][hidden] = 1;
        inputs[2][tileCount + hidden] = 1;

        boolean[][] movement = new Rook(1, "P1-R1")
                .visibilityBitmap(new Board(), 9, 4, Board.SIZE);
        for (int target = 0; target < 100; target++) {
            if (movement[target / Board.SIZE][target % Board.SIZE]) {
                inputs[0][baseInputLength + rookSource * tileCount + target] = 1;
            }
        }

        VisibilityCircuit circuit = new VisibilityCircuit(1, inputs);
        while (circuit.nextStepIndex() < circuit.stepCount()) {
            if (circuit.nextStepIsLinear()) {
                circuit.runNextLinearStep();
            } else {
                int layer = circuit.currentLayerIndex();
                int[] products = circuit.localProducts(layer);
                circuit.completeLayer(layer, products);
            }
        }
        int[] output = circuit.outputShares();

        check(output[blocker] == 1, "the first occupied square on a rook ray is visible");
        check(output[5 * Board.SIZE + 4] == 0, "a rook cannot see through an occupied intermediate square");
        check(output[hidden] == 0, "an unrelated square remains hidden");
        check(output[tileCount + (1 * identityCount + 4) * tileCount + blocker] == 1,
                "the visible blocker identity is returned to the observer");
        check(output[tileCount + (2 * identityCount) * tileCount + hidden] == 0,
                "a hidden piece identity is masked from the observer");
        check(output[VisibilityCircuit.OUTPUT_COUNT - 1] == 0,
                "the shared terminal bit stays clear while all four kings remain");
        System.out.println("VisibilityCircuitTest: blocker and identity checks passed.");
    }

    /** Sets one identity and occupancy bit in the owner's input vector. */
    private static void putIdentity(int[] ownerInput, int tile, int identity) {
        int tileCount = VisibilityCircuit.TILE_COUNT;
        ownerInput[tile] = 1;
        ownerInput[tileCount + identity * tileCount + tile] = 1;
    }

    /** Throws an assertion error when a described condition is false. */
    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
