package com.zugzwang.cli;

import com.zugzwang.core.Game;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The command line is where the abstraction is either real or it is not.
 *
 * <p>Every command takes a game name and runs the same code for all of them. If any of them
 * needed to know which game it had -- to render a board, to print a move, to decide when the
 * game is over -- the shared interface would not be carrying its weight, and these tests
 * would be the ones to notice.
 */
class MainTest {

    @Nested
    @DisplayName("the game registry")
    class Registry {

        @Test
        @DisplayName("every listed game can be built and played")
        void allGamesAreReachable() {
            for (String name : Games.NAMES) {
                Game<Object> game = Games.factory(name).get();

                assertNotNull(game, name + " did not build");
                assertEquals(name.equals("draughts") ? "checkers" : name, game.name());
                assertTrue(!game.legalMoves().isEmpty(), name + " has no opening moves");
                assertTrue(!game.render().isBlank(), name + " renders nothing");
                assertTrue(!Games.describe(name).isBlank(), name + " has no description");
            }
        }

        @Test
        @DisplayName("game-specific options are honoured")
        void optionsReachTheGame() {
            Game<Object> small = Games.factory("go", List.of("5")).get();
            assertEquals(26, small.legalMoves().size(),
                    "a five by five board has twenty-five points and a pass");

            Game<Object> position = Games.factory("chess",
                    List.of("4k3/8/8/8/8/8/8/4K3", "w", "-", "-", "0", "1")).get();
            assertTrue(position.render().contains("4k3/8/8/8/8/8/8/4K3"),
                    "the FEN should have been loaded, not the opening position");
        }

        @Test
        @DisplayName("aliases work and unknown names do not")
        void namesAreChecked() {
            assertEquals("checkers", Games.factory("draughts").get().name());
            assertEquals("othello", Games.factory("reversi").get().name());
            assertEquals("tictactoe", Games.factory("ttt").get().name());

            assertThrows(IllegalArgumentException.class, () -> Games.factory("backgammon"));
        }
    }

    @Nested
    @DisplayName("commands")
    class Commands {

        @Test
        @DisplayName("perft runs on every game and counts what it should")
        void perftWorksForEveryGame() {
            // The same command, the same code, five different sets of rules.
            assertTrue(run("perft", "chess", "--depth", "3").contains("8,902"));
            assertTrue(run("perft", "checkers", "--depth", "3").contains("302"));
            assertTrue(run("perft", "othello", "--depth", "3").contains("56"));
            assertTrue(run("perft", "tictactoe", "--depth", "3").contains("504"));
            // Eighty-one placements each answered by eighty-one, plus the pass answered by
            // all eighty-two: 6,561 + 82. Worked out rather than copied from the output, so
            // the test would notice if the pass ever stopped being generated.
            assertTrue(run("perft", "go", "--depth", "2").contains("6,643"));
        }

        @Test
        @DisplayName("analyse reports a move, a score and a playable line")
        void analyseProducesALine() {
            String output = run("analyse", "chess", "--depth", "4");

            assertTrue(output.contains("best move:"), output);
            assertTrue(output.contains("score:"), output);
            assertTrue(output.contains("line:"), output);
        }

        @Test
        @DisplayName("selfplay finishes a game on every board")
        void selfplayFinishes() {
            for (String name : List.of("tictactoe", "othello", "checkers")) {
                String output = run("selfplay", name, "--nodes", "200", "--quiet",
                        "--max-plies", "300");
                assertTrue(output.contains("result:"),
                        name + " did not report a result:\n" + output);
                assertTrue(!output.contains("unfinished"),
                        name + " did not finish:\n" + output);
            }
        }

        @Test
        @DisplayName("a match reports an Elo estimate with its error bar")
        void matchReports() {
            String output = run("match", "tictactoe", "--first", "alphabeta",
                    "--second", "random", "--games", "4", "--nodes", "200");

            assertTrue(output.contains("alphabeta vs random"), output);
            assertTrue(output.contains("Elo") || output.contains("floor"), output);
        }

        @Test
        @DisplayName("solve builds a tablebase and shows the longest win")
        void solveWorks() {
            String output = run("solve", "tictactoe");

            assertTrue(output.contains("legal positions"), output);
            assertTrue(output.contains("the longest win"), output);
        }

        @Test
        @DisplayName("bench measures every game")
        void benchWorks() {
            String output = run("bench");
            for (String name : Games.NAMES) {
                assertTrue(output.contains(name), name + " is missing from the benchmark");
            }
        }

        @Test
        @DisplayName("help is printed, and an unknown command is an error")
        void helpAndErrors() {
            assertTrue(run("help").contains("general game playing engine"));

            assertEquals(1, Main.run(new String[0]), "no arguments is a usage error");
            assertEquals(1, Main.run(new String[] {"nonsense"}));
            assertEquals(1, Main.run(new String[] {"perft", "backgammon"}),
                    "an unknown game is reported, not thrown");
            assertEquals(1, Main.run(new String[] {"analyse", "chess", "--engine", "psychic"}));
        }
    }

    /** Runs a command with the output captured. */
    private static String run(String... args) {
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();

        try {
            System.setOut(new PrintStream(captured, true, StandardCharsets.UTF_8));
            int status = Main.run(args);
            System.setOut(original);

            String output = captured.toString(StandardCharsets.UTF_8);
            assertEquals(0, status, "the command failed:\n" + output);
            return output;
        } finally {
            System.setOut(original);
        }
    }
}
