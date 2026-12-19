package fogchess.game;

/** Stable identity slots shared by the initial-board input and SMPC output formats. */
public enum PieceIdentity {
    ROOK_ONE("R1", 'R'),
    KING("K", 'K'),
    QUEEN("Q", 'Q'),
    ROOK_TWO("R2", 'R'),
    PAWN_ONE("P1", 'P'),
    PAWN_TWO("P2", 'P'),
    PAWN_THREE("P3", 'P'),
    PAWN_FOUR("P4", 'P');

    private final String idSuffix;
    private final char initial;

    /** Defines one stable piece ID suffix and its board rendering initial. */
    PieceIdentity(String idSuffix, char initial) {
        this.idSuffix = idSuffix;
        this.initial = initial;
    }

    /** Returns the ID suffix used after the player's {@code Pn-} prefix. */
    public String idSuffix() {
        return idSuffix;
    }

    /** Returns the character shown for this identity on the board. */
    public char initial() {
        return initial;
    }

    /** Returns the identity's zero-based slot in the fixed input vector. */
    public int slot() {
        return ordinal();
    }

    /** Finds an identity from a full ID such as {@code P3-P2}. */
    public static PieceIdentity fromId(String id) {
        int separator = id == null ? -1 : id.indexOf('-');
        if (separator < 0 || separator == id.length() - 1) {
            throw new IllegalArgumentException("Invalid starting-piece ID: " + id);
        }
        String suffix = id.substring(separator + 1);
        for (PieceIdentity identity : values()) {
            if (identity.idSuffix.equals(suffix)) return identity;
        }
        throw new IllegalArgumentException("Unsupported piece identity: " + id);
    }
}
