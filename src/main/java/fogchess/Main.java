package fogchess;

import fogchess.game.Game;
import fogchess.game.GamePhase;
import fogchess.game.GameState;
import fogchess.net.PeerNetwork;
import fogchess.net.PlayerEndpoint;

import java.nio.file.Path;
import java.util.List;
import java.util.Scanner;

/** Parses startup options and runs one player's command-line game loop. */
public final class Main {
    /** Prevents construction of the application entry-point class. */
    private Main() {
    }

    /** Starts the XML-RPC peer, waits for the other players, and advances game phases. */
    public static void main(String[] args) {
        try {
            Arguments options = Arguments.parse(args);
            List<PlayerEndpoint> endpoints = PlayerEndpoint.load(options.configPath());
            PlayerEndpoint self = endpoints.get(options.playerNumber() - 1);
            GameState state = new GameState(options.playerNumber());
            Game game = new Game(options.playerNumber(), state, options.verbose());

            try (PeerNetwork network = new PeerNetwork(self, endpoints, state, game, options.verbose())) {
                network.start();
                System.out.printf("Player %d listening at %s%n", options.playerNumber(), self.url());
                network.awaitAllPeers();
                System.out.println("All four players are connected. Enter moves as a1-b2.");
                game.refreshLocalView();
                Scanner input = new Scanner(System.in);
                int lastPrintedMoveRound = -1;
                int lastPrintedMovePhase = -1;

                while (!state.isGameOver()) {
                    GamePhase phase = state.currentPhase();
                    if (phase.isMove() && (phase.round() != lastPrintedMoveRound
                            || phase.index() != lastPrintedMovePhase)) {
                        game.printBoardAtMoveStart(phase);
                        lastPrintedMoveRound = phase.round();
                        lastPrintedMovePhase = phase.index();
                    }
                    if (phase.actor() != options.playerNumber()) {
                        Thread.sleep(200);
                        continue;
                    }

                    if (!network.awaitPhaseReady(phase)) {
                        Thread.sleep(250);
                        continue;
                    }

                    if (phase.isMove()) {
                        if (state.isEliminated(options.playerNumber())) {
                            game.log("Player is eliminated; automatically passing the move phase.");
                        } else {
                            game.takeTurn(input);
                        }
                    } else {
                        var visibility = network.calculateVisibilitySmpc(phase);
                        game.recordLocalVisibility(visibility);
                        if (visibility.gameOver()) state.markGameOver();
                        game.log("Reconstructed the SMPC visibility output for player " + options.playerNumber());
                    }

                    network.broadcastPhaseEnded(phase, state.isGameOver());
                    state.completeLocalPhase(phase);
                    if (!phase.isMove()) network.clearVisibilitySession(phase);
                    game.log("Completed " + phase.description() + "; next phase is "
                            + state.currentPhase().description());
                    game.log(game.debugState());
                }

                System.out.printf("Game over. Player %d is %s.%n", options.playerNumber(),
                        state.isEliminated(options.playerNumber()) ? "eliminated" : "the remaining player");
            }
        } catch (Exception exception) {
            if (containsHelp(args)) {
                return;
            }
            System.err.println("Fog of War Chess stopped: " + exception.getMessage());
            System.exit(1);
        }
    }

    /** Checks whether help was requested so its usage output is not followed by an error. */
    private static boolean containsHelp(String[] args) {
        for (String arg : args) {
            if ("--help".equals(arg) || "-h".equals(arg)) {
                return true;
            }
        }
        return false;
    }

    /** Parsed command-line settings for one process. */
    private record Arguments(int playerNumber, boolean verbose, Path configPath) {
        /** Parses the player number, verbosity option, and optional config path. */
        private static Arguments parse(String[] args) {
            int player = -1;
            boolean verbose = false;
            Path config = Path.of("config.txt");
            for (int index = 0; index < args.length; index++) {
                String arg = args[index];
                if ("--help".equals(arg) || "-h".equals(arg)) {
                    printUsage();
                    throw new IllegalArgumentException("Help requested.");
                } else if ("--verbose".equals(arg) || "-v".equals(arg)) {
                    verbose = true;
                } else if ("--config".equals(arg)) {
                    if (++index >= args.length) {
                        throw new IllegalArgumentException("--config requires a file path.");
                    }
                    config = Path.of(args[index]);
                } else if (arg.startsWith("-")) {
                    throw new IllegalArgumentException("Unknown option: " + arg);
                } else if (player < 0) {
                    player = Integer.parseInt(arg);
                } else {
                    throw new IllegalArgumentException("Only one player number is accepted.");
                }
            }
            if (player < 1 || player > 4) {
                printUsage();
                throw new IllegalArgumentException("Specify a player number from 1 to 4.");
            }
            return new Arguments(player, verbose, config);
        }

        /** Prints the supported command-line syntax. */
        private static void printUsage() {
            System.out.println("Usage: java -cp <classpath> fogchess.Main <player 1-4> [--verbose] [--config path]");
        }
    }
}
