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

To launch a player directly on macOS or Linux, use a colon between classpath entries:

```sh
java -cp 'lib/*:target/classes' fogchess.Main 1 --verbose
```

Run the rule checks, circuit check, and four-peer XML-RPC loopback check with `./run-tests.ps1` on Windows or `bash run-tests.sh` on macOS and Linux.

The program starts its XML-RPC listener, retries connections to the other three configured players, then begins the fixed phase sequence. Enter moves with files `a` through `j` and ranks `1` through `10`, for example `d2-d3`. Pieces are displayed as player number plus initial (`1R`, `2P`); `..` is a visible empty square and `??` is hidden.

Use `--config path` to load a different shared peer file. Use `--verbose` (or `-v`) to print connection attempts, phase transitions, bitmap sizes, local state summaries, and board fingerprints.

## Code layout

- `fogchess.Main` parses options, starts the local peer, and advances the game loop.
- `fogchess.game` contains the board, piece rules, coordinates, phase schedule, and each process's private and rendered game state. The starting position is public; after startup, each process stores its own pieces and only its own clear visibility map.
- `fogchess.net` loads peer endpoints, hosts the Apache XML-RPC listener, validates peer requests, and sends phase and capture messages.
- `fogchess.smpc.VisibilityCircuit` builds the deterministic arithmetic circuit. `VisibilitySmpc` shares inputs, processes multiplication layers serially, reconstructs outputs for the active observer, and clears phase data afterward.
- `src/test/java` contains standalone rule, circuit, and loopback network checks. The shell and PowerShell scripts compile with `javac` directly.

At each visibility phase, owners send one Shamir share of each occupancy and identity bit to every peer; the observer also shares its per-source movement map. Peers perform the same circuit in the same layer order. The observer reconstructs the clear view from two output shares. Phase completion broadcasts only whether the game is over, while a capture RPC sends only the victim-owned piece ID to its owner.

## Board and turn rules

Each edge has a back rank centered on columns or rows 3 through 6, leaving three empty squares at each end. In order along each edge are rook, king, queen, rook, with one pawn in front of each. Player 1 starts at the bottom facing up, Player 2 at the left facing right, Player 3 at the top facing down, and Player 4 at the right facing left. Players take turns 1 through 4. After each move, players 1 through 4 calculate visibility in order. A king capture eliminates that player's remaining pieces; the eliminated process stays online and secret-shares empty occupancy and identity inputs. Check, checkmate, castling, pawn double moves, en passant, and promotion are not implemented.

Each piece can produce a 10x10 visibility bitmap. During a visibility phase, all four players secret-share their occupancy and piece identity inputs. The observer also secret-shares its per-piece movement map. The peers evaluate the visibility formula with degree-one Shamir shares and BGW-style multiplication, including clear-ray blockers. Only the observer reconstructs the clear visibility map and visible piece identities, then builds its rendered board. At the start of every move phase, all four players print their current rendered view. Pawns see their forward square and both forward diagonals, including empty squares. Sliding pieces stop at the first occupied square. The optional depth parameter limits ray visibility; the prototype uses depth 10. If a live player has no legal moves, that move phase is automatically passed.

## Security boundary

This is a passive-security classroom demonstration, not a production cryptographic implementation. Input shares use the field `F_65521`; multiplication layers locally multiply shares, then use fresh degree-one reshares and degree reduction. The visible output is reconstructed by the observer from its own share and one peer's share. Other players retain shares. The circuit also reveals only a shared terminal bit to all peers, so they can close their connections when at most one king remains without learning who remains. Capture notices go only to the victim and contain the victim-owned piece ID, with no square or captor identity. Move coordinates are not sent. Peer traffic uses unauthenticated, unencrypted HTTP and the protocol assumes semi-honest participants; it does not protect against a player who sends malformed or deliberately misleading data. The fixed initial board is public and used to initialize each local view.
