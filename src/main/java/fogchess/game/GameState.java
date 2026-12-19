package fogchess.game;

import java.util.Arrays;

/** Per-process phase and knowledge state; no move coordinates are shared. */
public final class GameState {
    private final int localPlayer;
    private final boolean[] eliminated = new boolean[4];
    private String localVisibility;
    private int round;
    private int phaseIndex;
    private int lastCompletedRound = -1;
    private int lastCompletedIndex = -1;
    private int completedVisibilityRound = -1;
    private int lastEliminationRound = -1;
    private boolean gameOver;

    /** Creates phase and knowledge state for the specified local player. */
    public GameState(int localPlayer) {
        if (localPlayer < 1 || localPlayer > 4) {
            throw new IllegalArgumentException("There are exactly four players.");
        }
        this.localPlayer = localPlayer;
    }

    /** Returns the next phase slot known by this process. */
    public synchronized GamePhase currentPhase() {
        return GamePhase.at(round, phaseIndex);
    }

    /** Returns the current round number, starting at zero. */
    public synchronized int round() {
        return round;
    }

    /** Reports whether this process knows that a player was eliminated. */
    public synchronized boolean isEliminated(int player) {
        checkPlayer(player);
        return eliminated[player - 1];
    }

    /** Records local knowledge that a player lost its king. */
    public synchronized void eliminate(int player) {
        checkPlayer(player);
        if (!eliminated[player - 1]) {
            eliminated[player - 1] = true;
            lastEliminationRound = round;
        }
    }

    /** Counts players this process currently knows to be alive; this is local knowledge only. */
    public synchronized int aliveCount() {
        int count = 0;
        for (boolean isEliminated : eliminated) {
            if (!isEliminated) count++;
        }
        return count;
    }

    /** Reports whether the shared terminal bit has ended the game. */
    public synchronized boolean isGameOver() {
        return gameOver;
    }

    /** The SMPC circuit reveals this terminal bit to every peer, without revealing who remains. */
    public synchronized void markGameOver() {
        gameOver = true;
    }

    /** Returns this process's latest clear map for its own player, or {@code null} for any other player. */
    public synchronized String visibilityFor(int player) {
        checkPlayer(player);
        return player == localPlayer ? localVisibility : null;
    }

    /** Stores an observer's reconstructed map and marks it eliminated when the map is empty. */
    public synchronized void recordVisibility(int player, boolean[][] bitmap) {
        String encoded = encodeBitmap(bitmap);
        recordVisibility(player, encoded);
    }

    /** Stores an encoded observer map containing exactly 100 binary digits. */
    public synchronized void recordVisibility(int player, String bitmap) {
        checkPlayer(player);
        if (player != localPlayer) {
            throw new IllegalArgumentException("A process stores only its own clear visibility map.");
        }
        if (bitmap.length() != Board.SIZE * Board.SIZE || !bitmap.matches("[01]+")) {
            throw new IllegalArgumentException("Visibility bitmap must contain 100 binary digits.");
        }
        localVisibility = bitmap;
        if (isEmptyBitmap(bitmap)) {
            eliminate(player);
        }
    }

    /** Checks whether local phase state matches the advertised slot, actor, and type. */
    public synchronized boolean isPhaseReady(int expectedRound, int expectedIndex, int actor,
                                             GamePhase.Type type) {
        GamePhase expected = currentPhase();
        return expected.sameSlot(expectedRound, expectedIndex)
                && expected.actor() == actor && expected.type() == type;
    }

    /** Applies a peer's phase completion, treating an already-applied completion as idempotent. */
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

    /** Advances this process after it has completed its own current phase. */
    public synchronized void completeLocalPhase(GamePhase completed) {
        GamePhase expected = currentPhase();
        if (!expected.sameSlot(completed.round(), completed.index())
                || expected.actor() != completed.actor() || expected.type() != completed.type()) {
            throw new IllegalStateException("The local phase changed before it could be completed.");
        }
        advance(expected);
    }

    /** Records a completed slot and advances the fixed 20-phase round. */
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

    /** Returns a compact state summary for verbose logs. */
    public synchronized String debugSummary() {
        String[] statuses = new String[4];
        for (int player = 1; player <= 4; player++) {
            statuses[player - 1] = player + (eliminated[player - 1] ? " out" : " alive");
        }
        return "round=" + round + ", phase=" + phaseIndex + ", local=P" + localPlayer
                + ", players=" + Arrays.toString(statuses) + ", visibilityRound=" + completedVisibilityRound
                + ", lastEliminationRound=" + lastEliminationRound + ", gameOver=" + gameOver;
    }

    /** Encodes a 10-by-10 map in row-major order as 100 binary characters. */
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

    /** Reports whether an encoded visibility map contains no visible squares. */
    public static boolean isEmptyBitmap(String bitmap) {
        return bitmap.chars().noneMatch(character -> character == '1');
    }

    /** Rejects player numbers outside the fixed four-player game. */
    private void checkPlayer(int player) {
        if (player < 1 || player > 4) {
            throw new IllegalArgumentException("There are exactly four players.");
        }
    }
}
