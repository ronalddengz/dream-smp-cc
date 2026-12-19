package fogchess.game;

import java.util.List;

/** Clear visibility output reconstructed by its observer, plus the public terminal status.
 * @param bitmap observer's 10-by-10 clear visibility map
 * @param pieces identities and locations of pieces on visible squares
 * @param gameOver public bit indicating at most one king remains
 */
public record VisibilityResult(boolean[][] bitmap, List<VisiblePiece> pieces, boolean gameOver) {
    /** Copies the mutable map and list so the result cannot be changed through its inputs. */
    public VisibilityResult {
        bitmap = copy(bitmap);
        pieces = List.copyOf(pieces);
    }

    /** Returns an independent copy of the 10-by-10 visibility map. */
    public boolean[][] bitmap() {
        return copy(bitmap);
    }

    /** Deep-copies each row of a visibility map. */
    private static boolean[][] copy(boolean[][] bitmap) {
        boolean[][] copy = new boolean[bitmap.length][];
        for (int row = 0; row < bitmap.length; row++) {
            copy[row] = bitmap[row].clone();
        }
        return copy;
    }
}
