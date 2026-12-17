package fogchess.game;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public record Coordinate(int row, int col) {
    private static final Pattern INPUT = Pattern.compile("^([a-j])(10|[1-9])$", Pattern.CASE_INSENSITIVE);

    public static Coordinate parse(String text) {
        Matcher matcher = INPUT.matcher(text.trim().toLowerCase(Locale.ROOT));
        if (!matcher.matches()) {
            throw new IllegalArgumentException("Use a board coordinate from a1 through j10.");
        }
        int col = matcher.group(1).charAt(0) - 'a';
        int rank = Integer.parseInt(matcher.group(2));
        return new Coordinate(Board.SIZE - rank, col);
    }

    public String notation() {
        return String.valueOf((char) ('a' + col)) + (Board.SIZE - row);
    }
}
