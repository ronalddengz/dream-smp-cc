package fogchess.game;

/** One slot in the repeating four-player move and visibility sequence.
 * @param round zero-based round number
 * @param index phase slot from zero through nineteen
 * @param actor player number responsible for the phase
 * @param type move or visibility work performed in the slot
 */
public record GamePhase(int round, int index, int actor, Type type) {
    /** The two kinds of scheduled game phase. */
    public enum Type {
        MOVE,
        VISIBILITY
    }

    /** Returns the actor and type assigned to a phase index in a round. */
    public static GamePhase at(int round, int index) {
        if (index < 0 || index >= 20) {
            throw new IllegalArgumentException("Phase index must be from 0 through 19.");
        }
        if (index == 0) return new GamePhase(round, index, 1, Type.MOVE);
        if (index >= 1 && index <= 4) return new GamePhase(round, index, index, Type.VISIBILITY);
        if (index == 5) return new GamePhase(round, index, 2, Type.MOVE);
        if (index >= 6 && index <= 9) return new GamePhase(round, index, index - 5, Type.VISIBILITY);
        if (index == 10) return new GamePhase(round, index, 3, Type.MOVE);
        if (index >= 11 && index <= 14) return new GamePhase(round, index, index - 10, Type.VISIBILITY);
        if (index == 15) return new GamePhase(round, index, 4, Type.MOVE);
        return new GamePhase(round, index, index - 15, Type.VISIBILITY);
    }

    /** Reports whether this phase is a move phase. */
    public boolean isMove() {
        return type == Type.MOVE;
    }

    /** Returns a short display label for logs and terminal output. */
    public String description() {
        return isMove() ? "Player " + actor + " moves" : "Player " + actor + " calculates visibility";
    }

    /** Compares the round and slot index, independent of the actor and type fields. */
    public boolean sameSlot(int otherRound, int otherIndex) {
        return round == otherRound && index == otherIndex;
    }
}
