# Four-player Fog of War Chess

This is a terminal based, peer-to-peer Java demonstration of a four-player fog of war chess game. It uses a 10x10 board, a fixed four-player turn order, and XML-RPC over HTTP for peer messages.

## Requirements and startup

Install Java 17. Apache XML-RPC and its runtime jars are included under `lib/`; this project compiles directly with `javac` and does not require Maven. On Windows, use `compile.ps1`, `run-tests.ps1`, and `run-four.ps1`. On macOS or Linux, run `bash compile.sh`, `bash run-tests.sh`, and `bash run-four.sh`. Each player runs a separate process and chooses a player number from 1 to 4. All four processes read the same `config.txt`, with one peer endpoint per line in player-number order. A bare host uses that player's default port (9001 through 9004); an explicit `host:port` or `http://host:port` is also accepted.

For four local players, the included config uses `127.0.0.1` on all four lines. Run each process in a terminal:

```powershell
java -cp "lib/*;target/classes" fogchess.Main 1 --verbose
java -cp "lib/*;target/classes" fogchess.Main 2 --verbose
java -cp "lib/*;target/classes" fogchess.Main 3 --verbose
java -cp "lib/*;target/classes" fogchess.Main 4 --verbose
```

On Windows, launch four PowerShell terminals with:

```powershell
./run-four.ps1
```

On macOS or Linux, launch four terminals with:

```sh
bash run-four.sh
```

Run the rule checks and a four-peer XML-RPC loopback integration check with `./run-tests.ps1`.

The program starts its XML-RPC listener, retries connections to the other three configured players, then begins the fixed phase sequence. Enter moves with files `a` through `j` and ranks `1` through `10`, for example `d2-d3`. Pieces are displayed as player number plus initial (`1R`, `2P`); `..` is a visible empty square and `??` is hidden.

Use `--config path` to load a different shared peer file. Use `--verbose` (or `-v`) to print connection attempts, phase transitions, bitmap sizes, local state summaries, and board fingerprints.

## Board and turn rules

Each edge has a back rank centered on columns or rows 3 through 6, leaving three empty squares at each end. In order along each edge are rook, king, queen, rook, with one pawn in front of each. Player 1 starts at the bottom facing up, Player 2 at the left facing right, Player 3 at the top facing down, and Player 4 at the right facing left. Players take turns 1 through 4. After each move, players 1 through 4 calculate visibility in order. A king capture eliminates that player's remaining pieces; the eliminated process stays online and submits an empty visibility bitmap. Check, checkmate, castling, pawn double moves, en passant, and promotion are not implemented.

Each piece can produce a 10x10 visibility bitmap. During a visibility phase, the active player sends its bitmap to the other peers; each peer returns its own pieces located in visible squares, and the active player builds its rendered board from those replies. At the start of every move phase, all four players print their current rendered view. Pawns see their forward square and both forward diagonals, including empty squares. Sliding pieces stop at the first occupied square. The optional depth parameter limits ray visibility; the prototype uses depth 10. If a live player has no legal moves, that move phase is automatically passed.

## Security boundary

BGW and Shamir Secret Sharing are not implemented. The visibility phase deliberately sends each raw bitmap to the other three peers as a placeholder, without security. A move phase does not send move coordinates. This keeps the requested message boundary but means each process has only a local working copy and cannot synchronize remote piece movement or captures; legality and future visibility can therefore diverge after a remote move. The peer protocol is a scaffold for replacing these plaintext placeholder calculations with SMPC.
