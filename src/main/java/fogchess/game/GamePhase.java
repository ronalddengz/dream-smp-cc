package fogchess.game;

public record GamePhase(int round, int index, int actor, Type type) {
    public enum Type {
        MOVE,
        VISIBILITY
    }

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

    public boolean isMove() {
        return type == Type.MOVE;
    }

    public String description() {
        return isMove() ? "Player " + actor + " moves" : "Player " + actor + " calculates visibility";
    }

    public boolean sameSlot(int otherRound, int otherIndex) {
        return round == otherRound && index == otherIndex;
    }
}
