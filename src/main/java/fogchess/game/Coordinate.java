package fogchess.game;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Board coordinate stored as zero-based row and column indices.
 * @param row zero-based row, with row zero at rank 10
 * @param col zero-based column, with column zero at file a
 */
public record Coordinate(int row, int col) {
    private static final Pattern INPUT = Pattern.compile("^([a-j])(10|[1-9])$", Pattern.CASE_INSENSITIVE);

    /** Rejects coordinates outside the board's zero-based index range. */
    public Coordinate {
        if (!Board.inBounds(row, col)) {
            throw new IllegalArgumentException("Coordinate is outside the board.");
        }
    }

    /** Parses algebraic-style input such as {@code a1} or {@code j10}. */
    public static Coordinate parse(String text) {
        Matcher matcher = INPUT.matcher(text.trim().toLowerCase(Locale.ROOT));
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Use a board coordinate from a1 through j10.");
        }
        int col = matcher.group(1).charAt(0) - 'a';
        int rank = Integer.parseInt(matcher.group(2));
        return new Coordinate(Board.SIZE - rank, col);
    }

    /** Formats this coordinate using files {@code a-j} and ranks {@code 1-10}. */
    public String notation() {
        return String.valueOf((char) ('a' + col)) + (Board.SIZE - row);
    }
}
