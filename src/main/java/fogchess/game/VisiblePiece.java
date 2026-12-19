package fogchess.game;

/** Identity and coordinates for a piece visible to the requesting player.
 * @param player owning player number
 * @param id stable piece ID
 * @param initial single-character board display
 * @param row zero-based board row
 * @param col zero-based board column
 */
public record VisiblePiece(int player, String id, char initial, int row, int col) {
}
