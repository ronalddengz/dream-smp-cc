This project is a four player, peer to peer, fog of war chess implementation. It is not a production product. It's main goal is to demonstrate BGW and Shamir Secret Sharing Techniques. There are always four player, and the degree of each created secret is 1 (2 points needed for reconstruction). It is run text based in the terminal. There is a flag for verbose output which includes debug information about connection, game state, and computation happening. Implement this debugging information with verbose flag as the program is being written. Players interact through XML-RPC calls to each other.

Game startup is based on a shared config.txt file, which contains the IPs of each player, one on each line. For local use, use four ports on 127.0.0.1:9001-9004 (running in four seperate terminals). On user run, the user should specify which player number they are (1-4). Assume the users agree on their player numbers before player. When running the program, the user should try to establish an XML-RPC connection with each IP. Once each player has started the program, there should exist a connection between each player. A note on XML-RPC computations. THEY SHOULD NOT BE PARALLELIZED. 

The rules operate differnt from regular chess. The board state differs from regular chess. It is a 10x10 board. Each player has, left to right, a rook, king, queen, and rook in the back rank, and a pawn in front of each piece. There are three blank squares from each corner to the first piece. This pattern is repeated for each side of the board. Fog of War chess means that a player can only see the squares which their pieces can move to. Because of this, check/mate do not exist as they normally would. The king can be taken like a normal piece, at which point, all of that players pieces are removed from the board and they wait until the game is finished (but stay connected to assist with SMPC computations). Pawns move one square forward or take to the diagonal left or diagonal right (all three squares are visible to them even if a piece is not ther). En passant, promotion, and moving two spaces on the first move are not in the game. All other pieces move normally. In drawing the board, pieces are represented by player number + piece initial. In the back end, Pieces should be a parent class, and each piece type extents Piece. Pieces should have a function which calculates a visibilty bitmap. This is a bitmap of the board with all squares a piece can see marked as 1, and all others as 0. A piece can see itself. Add optional argument depth, which for pieces which can move multiple squares defines the range they can move.

The security is semi-honest/passive. We assume users are not actively trying to break the game, but trying to passively gain extra information. 

Each user maintains two seprate board states, their own board, and the board which they can see. The user also maintains game state information. The game progress as shown below. At the end of each point, the active player sends a message to all other players that the point has ended and it is time to progress to the next phase. If a player has lost the game, they automatically pass their active turns.

1. Player 1 Moves
2. Player 1 calculates board visbility
3. Player 2 calculates board visbility
4. Player 3 calculates board visbility
5. Player 4 calculates board visbility
6. Player 2 Moves
7. Player 1 calculates board visbility
8. Player 2 calculates board visbility
9. Player 3 calculates board visbility
10. Player 4 calculates board visbility
11. Player 3 Moves
12. Player 1 calculates board visbility
13. Player 2 calculates board visbility
14. Player 3 calculates board visbility
15. Player 4 calculates board visbility
16. Player 4 Moves
17. Player 1 calculates board visbility
18. Player 2 calculates board visbility
19. Player 3 calculates board visbility
20. Player 4 calculates board visbility
21. Repeat from start.

After a move, a player should communicate only that they have moved, and if they have taken a players piece, tell that player directly their piece was taken.

Calculating board visibility is where the SMPC comes in. FOR NOW DO NOT IMPLEMENT THE SMPC. 
Add a placehold which generates a visibilty bitmap with depth 10, and queries all other players that bitmap, with no security.

If all but one player is eliminated from the game, close all connections and end the game.

There is a small helper which runs four terminals at same time.

## Visibility Calculation

We wish to calculate the visible tiles for player $k$ without revealing
where any of the non-visible pieces are to player $k$, but also without
revealing where player $k$'s pieces are to the other players. Let the
game board consist of tiles $t_{ij}$, where $i$ and $j$ identify a row
and column. For each player $k \in \{1,2,3,4\}$, define

$$\mathrm{occ}_{k,ij} \in \{0,1\}$$

to indicate whether Player $k$ has a piece on tile $t_{ij}$. Since at
most one piece may occupy a tile at a time, the total occupancy of a
tile is

$$\mathrm{OCC}_{ij} = \sum_{k=1}^{4} \mathrm{occ}_{k,ij}.$$

For each tile $t_{ij}$ on our chess board, let

$$\mathrm{mov}_{k,ij} \in \{0,1\}$$

indicate whether a tile is in Player $k$'s moveset—that is, if one of
its pieces can reach it (ignoring pieces that may be blocking it) or if
it is within their area of the board. We will also let

$$v_{k,ij} \in \{0,1\}$$

be whether tile $t_{ij}$ is visible to player $k$. The visibility
calculation for pawns and kings is simple:

$$v_{k,ij} = \mathrm{mov}_{k,ij}.$$

For a piece of player $k$ on tile $t_{ab}$ looking toward tile $t_{ij}$
along a ray, let the ordered set of intermediate tiles be
$\{t_{c_1}, t_{c_2}, \ldots, t_{c_m}\}$. Define the blocking indicator:

$$B_{k,ab \to ij} = 1 - \prod_{\ell=1}^{m}\bigl(1 - \mathrm{OCC}_{c_\ell}\bigr)$$

This equals $0$ if every intermediate tile is empty (clear line of
sight), and $1$ if any intermediate tile is occupied.

We cannot simply run this calculation for tiles containing player $k$'s
sliding pieces, as that would reveal that there is a sliding piece on
that tile. So, the overall visibility calculation is:

$$v_{k,ij} = 1 - \prod_{(a,b)} \left(1 - \mathrm{mov}_{k,ij} \cdot \mathrm{occ}_{k,ab} \cdot (1 - B_{k,ab \to ij})\right)$$

For each tile $(a,b)$, the inner term
$\mathrm{mov}_{k,ij} \cdot \mathrm{occ}_{k,ab} \cdot (1 - B_{k,ab \to ij})$
equals $1$ only when all three conditions hold:

- $\mathrm{mov}_{k,ij} = 1$: tile $t_{ij}$ is on a ray of some piece
  type at $(a,b)$
- $\mathrm{occ}_{k,ab} = 1$: player $k$ actually has a piece at
  $(a,b)$
- $B_{k,ab \to ij} = 0$: the path from $(a,b)$ to $(i,j)$ is unblocked