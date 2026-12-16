# DREAM SMP C: beginner prototype

This is a small Java console prototype of a four-player, fog-of-war chess-like
game. It uses only the Java standard library.

## Run it

```text
javac Main.java
java Main
```

Rows and columns are numbered `0` through `9`. On a turn, enter the starting
row and column followed by the destination row and column, for example:

```text
1 3 2 3
```

Player 1 starts at the top of the board. Players 2, 3, and 4 start at the
right, bottom, and left, respectively. Each player starts with four pawns and
a back row containing two rooks, a king, and a queen. Pieces are displayed
with ASCII codes: the player number followed by `P` (pawn), `R` (rook), `K`
(king), or `Q` (queen), such as `1P` or `3Q`. `.` marks an empty visible
square, and `?` marks a square the current player cannot see.

## Prototype rules and limits

- Pawns move one square forward, or capture one square diagonally forward.
- Rooks move in straight lines; queens move in straight or diagonal lines;
  kings move one square in any direction.
- A piece cannot jump over another piece. Capturing a king ends the game.
- Check, checkmate, pawn promotion, and other full chess rules are not
  implemented.
- The game runs locally in one terminal and rotates turns between players.
  It does **not** implement peer-to-peer networking or secure multi-party
  computation (SMPC). The hidden squares are only hidden in the displayed
  board; this is not a privacy or security guarantee. A real SMPC/networked
  version would need a separate protocol and authenticated communication.
