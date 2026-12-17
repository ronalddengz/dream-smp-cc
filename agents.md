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