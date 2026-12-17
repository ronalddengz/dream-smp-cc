package fogchess.game;

import java.util.Arrays;

/** Per-process phase and knowledge state; no move coordinates are shared. */
public final class GameState {
    private final int localPlayer;
    private final boolean[] eliminated = new boolean[4];
    private final String[] visibilityByPlayer = new String[4];
    private final int[] visibilityRoundByPlayer = {-1, -1, -1, -1};
    private int round;
    private int phaseIndex;
    private int lastCompletedRound = -1;
    private int lastCompletedIndex = -1;
    private int completedVisibilityRound = -1;
    private int lastEliminationRound = -1;

    public GameState(int localPlayer) {
        if (localPlayer < 1 || localPlayer > 4) {
            throw new IllegalArgumentException("There are exactly four players.");
        }
        this.localPlayer = localPlayer;
    }

    public synchronized GamePhase currentPhase() {
        return GamePhase.at(round, phaseIndex);
    }

    public synchronized int round() {
        return round;
    }

    public synchronized boolean isEliminated(int player) {
        return eliminated[player - 1];
    }

    public synchronized void eliminate(int player) {
        if (!eliminated[player - 1]) {
            eliminated[player - 1] = true;
            lastEliminationRound = round;
        }
    }

    public synchronized int aliveCount() {
        int count = 0;
        for (boolean isEliminated : eliminated) {
            if (!isEliminated) count++;
        }
        return count;
    }

    public synchronized boolean isGameOver() {
        return aliveCount() <= 1 && lastEliminationRound >= 0
                && completedVisibilityRound >= lastEliminationRound
                && hasAllVisibilityForRound(lastEliminationRound);
    }

    public synchronized String visibilityFor(int player) {
        return visibilityByPlayer[player - 1];
    }

    public synchronized void recordVisibility(int visibilityRound, int player, boolean[][] bitmap) {
        String encoded = encodeBitmap(bitmap);
        recordVisibility(visibilityRound, player, encoded);
    }

    public synchronized void recordVisibility(int visibilityRound, int player, String bitmap) {
        if (bitmap.length() != Board.SIZE * Board.SIZE || !bitmap.matches("[01]+")) {
            throw new IllegalArgumentException("Visibility bitmap must contain 100 binary digits.");
        }
        int playerIndex = player - 1;
        visibilityByPlayer[playerIndex] = bitmap;
        visibilityRoundByPlayer[playerIndex] = visibilityRound;
        if (isEmptyBitmap(bitmap)) {
            eliminate(player);
        }
    }

    public synchronized boolean hasAllVisibilityForRound(int visibilityRound) {
        for (int receivedRound : visibilityRoundByPlayer) {
            if (receivedRound < visibilityRound) return false;
        }
        return true;
    }

    public synchronized boolean isPhaseReady(int expectedRound, int expectedIndex, int actor,
                                             GamePhase.Type type) {
        GamePhase expected = currentPhase();
        return expected.sameSlot(expectedRound, expectedIndex)
                && expected.actor() == actor && expected.type() == type;
    }

    public synchronized boolean applyRemoteCompletion(int completedRound, int completedIndex,
                                                      int actor, GamePhase.Type type) {
        long completedSequence = (long) completedRound * 20 + completedIndex;
        long currentSequence = (long) round * 20 + phaseIndex;
        GamePhase reported = GamePhase.at(completedRound, completedIndex);
        if (reported.actor() != actor || reported.type() != type) {
            return false;
        }
        if (completedSequence < currentSequence
                || (lastCompletedRound == completedRound && lastCompletedIndex == completedIndex)) {
            return true;
        }
        GamePhase expected = currentPhase();
        if (!expected.sameSlot(completedRound, completedIndex)
                || expected.actor() != actor || expected.type() != type) {
            return false;
        }
        advance(expected);
        return true;
    }

    public synchronized void completeLocalPhase(GamePhase completed) {
        GamePhase expected = currentPhase();
        if (!expected.sameSlot(completed.round(), completed.index())
                || expected.actor() != completed.actor() || expected.type() != completed.type()) {
            throw new IllegalStateException("The local phase changed before it could be completed.");
        }
        advance(expected);
    }

    private void advance(GamePhase completed) {
        lastCompletedRound = completed.round();
        lastCompletedIndex = completed.index();
        if (completed.index() == 19) {
            completedVisibilityRound = completed.round();
            round++;
            phaseIndex = 0;
        } else {
            phaseIndex++;
        }
    }

    public synchronized String debugSummary() {
        String[] statuses = new String[4];
        for (int player = 1; player <= 4; player++) {
            statuses[player - 1] = player + (eliminated[player - 1] ? " out" : " alive");
        }
        return "round=" + round + ", phase=" + phaseIndex + ", local=P" + localPlayer
                + ", players=" + Arrays.toString(statuses) + ", visibilityRound=" + completedVisibilityRound
                + ", lastEliminationRound=" + lastEliminationRound;
    }

    public static String encodeBitmap(boolean[][] bitmap) {
        if (bitmap.length != Board.SIZE) {
            throw new IllegalArgumentException("Visibility map must have 10 rows.");
        }
        StringBuilder encoded = new StringBuilder(Board.SIZE * Board.SIZE);
        for (boolean[] row : bitmap) {
            if (row.length != Board.SIZE) {
                throw new IllegalArgumentException("Visibility map must have 10 columns.");
            }
            for (boolean cell : row) encoded.append(cell ? '1' : '0');
        }
        return encoded.toString();
    }

    public static boolean isEmptyBitmap(String bitmap) {
        return bitmap.chars().noneMatch(character -> character == '1');
    }
}
