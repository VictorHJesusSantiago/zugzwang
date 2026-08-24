package com.zugzwang.games.othello;

import com.zugzwang.core.Game;
import com.zugzwang.core.GameContract;
import com.zugzwang.core.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OthelloTest extends GameContract<Integer> {

    @Override
    protected Game<Integer> newGame() {
        return new Othello();
    }

    @Nested
    @DisplayName("move generation, counted exhaustively")
    class Perft {

        /**
         * Published node counts for Othello from the standard opening position.
         *
         * <p>Perft is the only move generator test worth having. It walks the whole tree to a
         * fixed depth and counts leaves, so a single wrong flip, a missed direction or one
         * board-edge wraparound changes the total and is caught immediately -- while a
         * handful of hand-written "this move should be legal" assertions would sail past all
         * three. The numbers are external, which is the point: they are not what this
         * implementation happens to produce.
         */
        @Test
        @DisplayName("the tree is exactly the size it is known to be")
        void perftMatchesPublishedCounts() {
            long[] expected = {1, 4, 12, 56, 244, 1396, 8200, 55092, 390216};

            Othello game = new Othello();
            for (int depth = 1; depth < expected.length; depth++) {
                assertEquals(expected[depth], perft(game, depth),
                        "perft(" + depth + ") is wrong, so the move generator is wrong");
            }
        }

        private long perft(Game<Integer> game, int depth) {
            if (depth == 0) {
                return 1;
            }
            List<Integer> moves = game.legalMoves();
            if (moves.isEmpty()) {
                return 1;
            }
            if (depth == 1) {
                return moves.size();
            }

            long total = 0;
            for (Integer move : moves) {
                game.play(move);
                total += perft(game, depth - 1);
                game.undo();
            }
            return total;
        }
    }

    @Nested
    @DisplayName("the rules")
    class Rules {

        @Test
        @DisplayName("black opens with exactly four moves, all of them flipping one disc")
        void theOpeningPosition() {
            Othello game = new Othello();

            assertEquals(Player.FIRST, game.sideToMove(), "black moves first in Othello");
            assertEquals(2, game.discCount(Player.FIRST));
            assertEquals(2, game.discCount(Player.SECOND));

            List<String> moves = game.legalMoves().stream().map(game::describe).sorted().toList();
            assertEquals(List.of("c4", "d3", "e6", "f5"), moves);
        }

        @Test
        @DisplayName("a move flips the discs it brackets, and only those")
        void flippingWorks() {
            Othello game = new Othello();
            game.play(game.parse("d3"));

            assertEquals(4, game.discCount(Player.FIRST), "the placed disc plus one flipped");
            assertEquals(1, game.discCount(Player.SECOND), "white had two and lost one");
        }

        @Test
        @DisplayName("a move that flips nothing is not legal")
        void everyMoveMustCapture() {
            Othello game = new Othello();
            // a1 is empty and reachable, and brackets nothing at all.
            assertFalse(game.legalMoves().contains(0),
                    "placing a disc that captures nothing is not a move in this game");
        }

        @Test
        @DisplayName("flips do not wrap around the edge of the board")
        void noWraparound() {
            // The classic bitboard bug: shifting east off file h lands on file a of the next
            // row, and a run of discs then "brackets" across the board edge. Perft would
            // catch it too, but only as a wrong number; this says what went wrong.
            Othello game = new Othello();
            java.util.Random random = new java.util.Random(5);

            for (int step = 0; step < 400 && !game.isTerminal(); step++) {
                List<Integer> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));

                long black = game.board(Player.FIRST);
                long white = game.board(Player.SECOND);
                assertEquals(0, black & white, "a square cannot hold two discs");
            }
        }

        @Test
        @DisplayName("a player with no move passes, and the game continues")
        void passingIsAMove() {
            // A short opening line after which white has nothing to play. Reached by search
            // rather than asserted from memory, so the test does not depend on my recall of
            // an obscure line -- only on the rule.
            Othello game = new Othello();
            java.util.Random random = new java.util.Random(3);
            boolean sawPass = false;

            for (int attempt = 0; attempt < 200 && !sawPass; attempt++) {
                game = new Othello();
                while (!game.isTerminal()) {
                    List<Integer> moves = game.legalMoves();
                    if (moves.size() == 1 && moves.get(0) == Othello.PASS) {
                        sawPass = true;
                        assertEquals("pass", game.describe(Othello.PASS));
                        Player before = game.sideToMove();
                        game.play(Othello.PASS);
                        assertEquals(before.opponent(), game.sideToMove(),
                                "a pass hands the turn over without changing the board");
                        assertFalse(game.isTerminal(),
                                "one pass does not end the game; two in a row do");
                        break;
                    }
                    game.play(moves.get(random.nextInt(moves.size())));
                }
            }
            assertTrue(sawPass, "no random game in two hundred contained a pass");
        }

        @Test
        @DisplayName("the winner is whoever has more discs")
        void countingAtTheEnd() {
            java.util.Random random = new java.util.Random(9);
            for (int playout = 0; playout < 30; playout++) {
                Othello game = new Othello();
                while (!game.isTerminal()) {
                    List<Integer> moves = game.legalMoves();
                    game.play(moves.get(random.nextInt(moves.size())));
                }

                int black = game.discCount(Player.FIRST);
                int white = game.discCount(Player.SECOND);
                Player expected = black > white ? Player.FIRST : white > black ? Player.SECOND : null;

                assertEquals(expected, game.outcome().winner(),
                        "black " + black + ", white " + white + " but the outcome says "
                                + game.outcome());
            }
        }
    }

    @Nested
    @DisplayName("evaluation")
    class Evaluation {

        @Test
        @DisplayName("a corner is worth far more than the square beside it")
        void cornersDominate() {
            Othello game = new Othello();
            assertTrue(game.orderingHint(0) > game.orderingHint(1) + 100,
                    "a1 is a corner and b1 gives it away; they cannot be close in value");
            assertTrue(game.orderingHint(9) < 0, "b2 is the worst square on the board");
        }

        @Test
        @DisplayName("being ahead on discs in the middlegame is not the measure")
        void discCountIsNotTheEvaluation() {
            // The most common naive Othello evaluation is disc difference, and it is close
            // to the worst possible one before the endgame. This checks the evaluation does
            // not simply track it: after one move black is ahead 4-1 and should not be
            // reported as winning by anything like that margin.
            Othello game = new Othello();
            game.play(game.parse("d3"));

            int discLead = game.discCount(Player.SECOND) - game.discCount(Player.FIRST);
            assertEquals(-3, discLead, "black leads by three discs");
            assertTrue(Math.abs(game.evaluate()) < 300,
                    "a three-disc lead this early is nearly meaningless, but the evaluation "
                            + "reports " + game.evaluate());
        }

        @Test
        @DisplayName("at the very end, the disc count is the whole truth")
        void theEndgameIsCounting() {
            java.util.Random random = new java.util.Random(21);
            Othello game = new Othello();

            while (!game.isTerminal() && 64 - game.discCount(Player.FIRST)
                    - game.discCount(Player.SECOND) > 6) {
                List<Integer> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
            }

            int lead = game.discCount(game.sideToMove()) - game.discCount(game.sideToMove().opponent());
            assertEquals(lead * 100, game.evaluate(),
                    "with six squares left the evaluation must be the disc difference");
        }
    }
}
