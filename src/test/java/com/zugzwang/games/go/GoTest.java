package com.zugzwang.games.go;

import com.zugzwang.core.Game;
import com.zugzwang.core.GameContract;
import com.zugzwang.core.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoTest extends GameContract<Integer> {

    @Override
    protected Game<Integer> newGame() {
        return new Go(9);
    }

    @Override
    protected int playouts() {
        return 8;
    }

    @Override
    protected int playoutLimit() {
        return 4000;
    }

    @Override
    @Test
    @DisplayName("the empty board is worth minus the komi to black")
    protected void evaluationIsRelativeToTheSideToMove() {
        // The contract's default expects a symmetric start. Go is not symmetric: white is
        // compensated for moving second, and 6.5 points of komi is exactly that asymmetry
        // made explicit. An evaluation of zero here would mean the komi had been forgotten.
        Go game = new Go(9, 6.5);
        assertEquals(-130, game.evaluate(),
                "black is 6.5 points behind before a stone is played, on the engine's scale "
                        + "of twenty centipawns to the point");
    }

    @Nested
    @DisplayName("capture")
    class Capture {

        @Test
        @DisplayName("a group with no liberties comes off the board")
        void surroundingCaptures() {
            Go game = new Go(5);
            game.setUp(
                ".O...",
                "OXO..",
                ".....",
                ".....",
                ".....");
            game.setSideToMove(Player.SECOND);

            assertEquals('X', game.stoneAt(game.pointOf(1, 1)));
            game.play(game.parse("B3"));      // the last liberty, below the black stone

            assertEquals('.', game.stoneAt(game.pointOf(1, 1)),
                    "the black stone is surrounded on all four sides:\n" + game.render());
        }

        @Test
        @DisplayName("a whole connected group dies together")
        void groupsAreCapturedWhole() {
            Go game = new Go(5);
            game.setUp(
                ".OO..",
                ".XXO.",
                ".OO..",
                ".....",
                ".....");
            game.setSideToMove(Player.SECOND);

            game.play(game.parse("A4"));      // closes the group's one remaining liberty

            assertEquals('.', game.stoneAt(game.pointOf(1, 1)));
            assertEquals('.', game.stoneAt(game.pointOf(1, 2)),
                    "both stones are one group and go together:\n" + game.render());
        }

        @Test
        @DisplayName("suicide is illegal")
        void noSuicide() {
            Go game = new Go(5);
            game.setUp(
                ".O...",
                "O.O..",
                ".O...",
                ".....",
                ".....");
            game.setSideToMove(Player.FIRST);

            Integer middle = game.pointOf(1, 1);
            assertFalse(game.legalMoves().contains(middle),
                    "playing into a point surrounded by white fills your own last liberty:\n"
                            + game.render());
        }

        @Test
        @DisplayName("but filling your own last liberty is legal if it captures first")
        void captureBeatsSuicide() {
            // The rule that makes Go what it is, and the one an implementation gets wrong by
            // counting liberties before removing the captured stones instead of after.
            // Black plays into a point with no liberties of its own -- and white's group dies
            // on the way in, which hands the liberty straight back.
            Go game = new Go(5);
            game.setUp(
                "OX...",
                ".OX..",
                "OX...",
                "XX...",
                ".....");
            game.setSideToMove(Player.FIRST);

            Integer point = game.pointOf(1, 0);
            assertTrue(game.legalMoves().contains(point),
                    "A4 captures the white group and is therefore legal:\n" + game.render());

            game.play(point);
            assertEquals('X', game.stoneAt(point), "the black stone stays on the board");
            assertEquals('.', game.stoneAt(game.pointOf(0, 0)), "the white stone above is gone");
            assertEquals('.', game.stoneAt(game.pointOf(2, 0)), "and the one below");
        }
    }

    @Nested
    @DisplayName("ko")
    class Ko {

        @Test
        @DisplayName("an immediate recapture is forbidden")
        void theKoRule() {
            Go game = new Go(5);
            game.setUp(
                ".XO..",
                "X.XO.",
                ".XO..",
                ".....",
                ".....");
            game.setSideToMove(Player.SECOND);

            // White captures the black stone at B4 by playing into the ko point.
            Integer koPoint = game.pointOf(1, 1);
            game.play(koPoint);
            assertEquals('O', game.stoneAt(koPoint));
            assertEquals('.', game.stoneAt(game.pointOf(1, 2)), "the black stone was taken");

            // Black taking straight back would restore the position exactly, which is the
            // one thing the ko rule exists to forbid. Without it the two players repeat
            // forever and no game ever ends.
            Integer recapture = game.pointOf(1, 2);
            assertFalse(game.legalMoves().contains(recapture),
                    "immediate recapture recreates the previous position:\n" + game.render());
        }

        @Test
        @DisplayName("superko catches cycles longer than one move")
        void positionalSuperko() {
            // Every position that has occurred is remembered, not only the last one. This is
            // stricter than the simple ko rule, and it is what guarantees a random playout
            // terminates -- a game that may not repeat a position cannot run forever.
            Go game = new Go(5);
            Random random = new Random(31);

            java.util.Set<Long> seen = new java.util.HashSet<>();
            seen.add(game.hash());

            for (int move = 0; move < 200 && !game.isTerminal(); move++) {
                List<Integer> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));

                if (game.passesInARow() == 0) {
                    assertTrue(seen.add(game.hash()),
                            "a stone was placed and recreated a position that had already "
                                    + "occurred, which superko forbids:\n" + game.render());
                }
            }
        }
    }

    @Nested
    @DisplayName("passing and the end of the game")
    class Ending {

        @Test
        @DisplayName("passing is always legal")
        void passIsAlwaysThere() {
            Go game = new Go(5);
            assertTrue(game.legalMoves().contains(Go.PASS));
            assertEquals("pass", game.describe(Go.PASS));

            Random random = new Random(6);
            for (int move = 0; move < 40 && !game.isTerminal(); move++) {
                assertTrue(game.legalMoves().contains(Go.PASS),
                        "there is no position in Go where a player may not pass");
                List<Integer> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
            }
        }

        @Test
        @DisplayName("two passes end the game, one does not")
        void twoPassesEndIt() {
            Go game = new Go(5);

            game.play(Go.PASS);
            assertFalse(game.isTerminal(), "one pass hands the turn over and nothing more");
            assertEquals(1, game.passesInARow());

            game.play(Go.PASS);
            assertTrue(game.isTerminal());
            assertTrue(game.legalMoves().isEmpty());
        }

        @Test
        @DisplayName("a pass in between resets the count")
        void passesMustBeConsecutive() {
            Go game = new Go(5);
            game.play(Go.PASS);
            game.play(game.pointOf(2, 2));
            assertEquals(0, game.passesInARow());

            game.play(Go.PASS);
            assertFalse(game.isTerminal(), "these two passes were not consecutive");
        }
    }

    @Nested
    @DisplayName("scoring")
    class Scoring {

        @Test
        @DisplayName("area score is stones plus the empty points only you can reach")
        void areaScoring() {
            // Black holds the left three columns and has one enclosed empty point inside
            // them; white holds the right two and encloses nothing.
            Go game = new Go(5);
            game.setUp(
                "X.XOO",
                "XXXOO",
                "XXXOO",
                "XXXOO",
                "XXXOO");

            double[] score = game.score();
            assertEquals(15, score[0],
                    "fourteen stones plus the one empty point only black can reach");
            assertEquals(10 + 6.5, score[1], "ten stones, no territory, and komi");
        }

        @Test
        @DisplayName("an empty region touching both colours belongs to neither")
        void neutralPoints() {
            Go game = new Go(3);
            game.setUp(
                "X.O",
                "X.O",
                "X.O");

            double[] score = game.score();
            assertEquals(3, score[0], "the middle column touches both, so it is nobody's");
            assertEquals(3 + 6.5, score[1]);
        }

        @Test
        @DisplayName("komi decides an otherwise tied board, so there are no draws")
        void komiBreaksTies() {
            Go game = new Go(4, 6.5);
            game.setUp(
                "XXOO",
                "XXOO",
                "XXOO",
                "XXOO");
            game.play(Go.PASS);
            game.play(Go.PASS);

            assertEquals(Player.SECOND, game.outcome().winner(),
                    "eight stones each, and white keeps the komi: " + game.outcome());
            assertTrue(game.outcome().reason().startsWith("W+6.5"));
        }

        @Test
        @DisplayName("a whole-number komi allows a tie")
        void integerKomiCanDraw() {
            Go game = new Go(4, 0.0);
            game.setUp(
                "XXOO",
                "XXOO",
                "XXOO",
                "XXOO");
            game.play(Go.PASS);
            game.play(Go.PASS);

            assertTrue(game.outcome().isDraw(), "with no komi this is a tie: " + game.outcome());
            assertEquals("jigo", game.outcome().reason());
        }
    }

    @Nested
    @DisplayName("playouts")
    class Playouts {

        @Test
        @DisplayName("the random policy refuses to fill its own eyes")
        void eyesAreProtected() {
            // A black group with two eyes is alive and must stay alive. A uniformly random
            // player fills them in, kills its own group, and the board reopens -- which is
            // why random Go playouts wander for hundreds of moves and mean very little.
            Go game = new Go(5);
            game.setUp(
                "XX.XX",
                "X.XXX",
                "XXXXX",
                "XXXXX",
                "XXXXX");
            game.setSideToMove(Player.FIRST);

            Random random = new Random(12);
            for (int attempt = 0; attempt < 200; attempt++) {
                Integer move = game.randomMove(random);
                assertEquals(Go.PASS, move,
                        "the only empty points are black's two eyes, so black should pass "
                                + "rather than play " + game.describe(move));
            }
        }

        @Test
        @DisplayName("a full playout finishes, and finishes quickly")
        void playoutsTerminate() {
            Random random = new Random(88);

            for (int playout = 0; playout < 20; playout++) {
                Go game = new Go(9);
                int moves = 0;

                while (!game.isTerminal() && moves < 1000) {
                    Integer move = game.randomMove(random);
                    assertNotNull(move);
                    game.play(move);
                    moves++;
                }

                assertTrue(game.isTerminal(),
                        "a playout ran past a thousand moves, so Monte Carlo search on this "
                                + "game would never return:\n" + game.render());
                assertTrue(moves < 400,
                        "an eye-protecting playout on a nine by nine board should take a few "
                                + "hundred moves at most, not " + moves);
            }
        }
    }

    @Nested
    @DisplayName("notation")
    class Notation {

        @Test
        @DisplayName("columns skip the letter I")
        void theMissingLetter() {
            Go game = new Go(19);

            assertEquals("A19", game.describe(game.pointOf(0, 0)));
            assertEquals("H19", game.describe(game.pointOf(0, 7)));
            assertEquals("J19", game.describe(game.pointOf(0, 8)),
                    "Go boards have no I column, because it reads as a one");
            assertEquals("T19", game.describe(game.pointOf(0, 18)));
            assertEquals("A1", game.describe(game.pointOf(18, 0)));
        }

        @Test
        @DisplayName("an occupied point does not parse")
        void occupiedPointsAreNotMoves() {
            Go game = new Go(9);
            game.play(game.parse("E5"));
            assertNull(game.parse("E5"), "there is already a stone there");
        }
    }
}
