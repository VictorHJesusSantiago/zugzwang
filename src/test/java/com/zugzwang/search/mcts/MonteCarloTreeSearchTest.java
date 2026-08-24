package com.zugzwang.search.mcts;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.tictactoe.TicTacToe;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
import com.zugzwang.search.minimax.AlphaBeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Monte Carlo tree search is a statistical algorithm, which makes it awkward to test: it is
 * allowed to be wrong, just not often, and not about anything that matters.
 *
 * <p>So it is not tested against an exact value the way alpha-beta is. It is tested against
 * the two things it must never get wrong -- the sign of its own statistics, and a move that
 * throws away a drawn or won game -- with alpha-beta on tic-tac-toe supplying ground truth
 * for the second.
 */
class MonteCarloTreeSearchTest {

    private static final int PLAYOUTS = 4000;

    @Nested
    @DisplayName("playing strength")
    class Strength {

        @Test
        @DisplayName("it never turns a drawn position into a lost one")
        void itNeverBlunders() {
            AlphaBeta<Integer> truth = new AlphaBeta<>();
            int checked = 0;

            for (Game<Integer> position : positions(60)) {
                int valueBefore = truth.search(position, SearchLimits.depth(9)).score();

                Integer chosen = new MonteCarloTreeSearch<Integer>()
                        .bestMove(position, SearchLimits.nodes(PLAYOUTS));
                assertNotNull(chosen);

                position.play(chosen);
                // After the move it is the opponent's turn, so their value is the negation of
                // ours -- which is the whole reason to compare in this direction rather than
                // eyeballing the move.
                int valueAfter = -truth.search(position, SearchLimits.depth(9)).score();
                position.undo();

                // Compared by category, not by score. In a position that is already lost
                // every move loses, and they differ only in how many plies the loss takes --
                // something this search has no reason to care about and no obligation to
                // optimise. What it must never do is turn a win into a draw, or a draw into
                // a loss.
                assertTrue(category(valueAfter) >= category(valueBefore),
                        "the search gave away a " + describe(valueBefore) + " for a "
                                + describe(valueAfter) + " by playing "
                                + position.describe(chosen) + ":\n" + position.render());
                checked++;
            }
            assertTrue(checked >= 60);
        }

        @Test
        @DisplayName("a win in one is taken")
        void takesTheImmediateWin() {
            TicTacToe game = position(0, 7, 1, 8);
            SearchResult<Integer> result = new MonteCarloTreeSearch<Integer>()
                    .search(game, SearchLimits.nodes(PLAYOUTS));

            assertEquals(2, result.bestMove(), "c3 wins on the spot");
            assertTrue(result.score() > 0, "a won position must not report a negative score");
        }

        @Test
        @DisplayName("a losing threat is blocked")
        void blocksTheThreat() {
            TicTacToe game = position(4, 0, 6, 1);
            Integer chosen = new MonteCarloTreeSearch<Integer>()
                    .bestMove(game, SearchLimits.nodes(PLAYOUTS));

            assertEquals(2, chosen, "X must take c3 or lose at once\n" + game.render());
        }

        @Test
        @DisplayName("two searches play out a draw against each other")
        void selfPlayIsDrawn() {
            for (int seed = 0; seed < 6; seed++) {
                TicTacToe game = new TicTacToe();
                MonteCarloTreeSearch<Integer> first = seeded(seed);
                MonteCarloTreeSearch<Integer> second = seeded(seed + 100);

                while (!game.isTerminal()) {
                    MonteCarloTreeSearch<Integer> toMove =
                            game.sideToMove() == Player.FIRST ? first : second;
                    Integer move = toMove.bestMove(game, SearchLimits.nodes(PLAYOUTS));
                    game.play(move);
                    first.advance(move);
                    second.advance(move);
                }

                assertTrue(game.outcome().isDraw(),
                        "tic-tac-toe is a draw, but the game ended " + game.outcome()
                                + " with seed " + seed + ":\n" + game.render());
            }
        }
    }

    @Nested
    @DisplayName("the solver extension")
    class Solver {

        @Test
        @DisplayName("a position near the end is solved outright, and cheaply")
        void itSolvesWhatItCanReach() {
            // Five empty squares, so the remaining tree is small enough to exhaust. With
            // proof propagation the search should not merely converge on the right move --
            // it should come back with a proof and stop.
            TicTacToe game = position(4, 0, 8, 2);

            MonteCarloTreeSearch<Integer> engine = new MonteCarloTreeSearch<>();
            SearchResult<Integer> result = engine.search(game, SearchLimits.nodes(200_000));

            assertTrue(engine.root().isProven(),
                    "the whole subtree is reachable, so this position must end up proven");
            assertEquals(0, result.score(), "the position is a draw with best play");
            assertTrue(result.nodes() < 5_000,
                    "a proof this small should cost a few hundred playouts, not "
                            + result.nodes() + ". A search that keeps running after the "
                            + "answer is certain is not propagating its proofs.");
        }

        @Test
        @DisplayName("the opening converges on the true value even without a full proof")
        void itConvergesWhereItCannotProve() {
            // The opening position cannot be proven this way and is not expected to be.
            // Exhausting 5,478 positions takes exhaustive search; UCT deliberately does the
            // opposite, concentrating on the lines that look worth confirming and exploring
            // the rest only logarithmically. Measured, it proves five of the nine root moves
            // at eight million playouts and would take far longer for the rest.
            //
            // What it must do is converge. This is the regression guard for that: an earlier
            // version of the selection rule dropped every proven child from consideration,
            // and the score drifted away from zero towards a confident, wrong belief that
            // the opening position was winning.
            SearchResult<Integer> result = new MonteCarloTreeSearch<Integer>()
                    .search(new TicTacToe(), SearchLimits.nodes(200_000));

            assertTrue(Math.abs(result.score()) < 60,
                    "tic-tac-toe is a draw, so the score should sit near zero, not at "
                            + result.score());
        }

        @Test
        @DisplayName("a proven win is reported as a win, not as a percentage")
        void aProofBeatsAnAverage() {
            SearchResult<Integer> result = new MonteCarloTreeSearch<Integer>()
                    .search(position(0, 7, 1, 8), SearchLimits.nodes(PLAYOUTS));

            assertTrue(result.decisive(),
                    "the win is forced and proven, so the score should say so rather than "
                            + "report a win rate: " + result.score());
        }

        @Test
        @DisplayName("without it, the same position still finds the win")
        void theSearchWorksWithoutTheSolver() {
            MonteCarloTreeSearch.Options options = new MonteCarloTreeSearch.Options();
            options.solver = false;

            Integer chosen = new MonteCarloTreeSearch<Integer>(options)
                    .bestMove(position(0, 7, 1, 8), SearchLimits.nodes(PLAYOUTS));

            assertEquals(2, chosen, "plain averaging should still find a win in one");
        }
    }

    @Nested
    @DisplayName("statistics")
    class Statistics {

        @Test
        @DisplayName("a child's win rate belongs to the player who chose it")
        void theValueConventionIsRight() {
            // O to move, having just been given a free move. X threatens nothing.
            // Whatever O plays, O's own win rate at the chosen child must be the higher one
            // -- if the sign is inverted, the search stores its opponent's success as its own
            // and every statistic in the tree is a mirror of the truth.
            TicTacToe game = position(0, 4, 8);
            MonteCarloTreeSearch<Integer> engine = new MonteCarloTreeSearch<>();
            engine.search(game, SearchLimits.nodes(PLAYOUTS));

            var children = engine.root().children();
            assertTrue(children.size() > 1);

            var best = children.stream()
                    .max((a, b) -> Integer.compare(a.visits(), b.visits()))
                    .orElseThrow();
            var worst = children.stream()
                    .filter(child -> child.visits() > 20)
                    .min((a, b) -> Double.compare(a.winRate(), b.winRate()))
                    .orElseThrow();

            assertTrue(best.winRate() >= worst.winRate(),
                    "the most-visited child has a win rate of " + best.winRate()
                            + " while another child scores " + worst.winRate()
                            + ", which means visits and value disagree about who is winning");
        }

        @Test
        @DisplayName("more playouts means more visits at the root")
        void theBudgetIsSpent() {
            SearchResult<Integer> small = new MonteCarloTreeSearch<Integer>()
                    .search(new TicTacToe(), SearchLimits.nodes(500));
            SearchResult<Integer> large = new MonteCarloTreeSearch<Integer>()
                    .search(new TicTacToe(), SearchLimits.nodes(5000));

            assertTrue(small.nodes() <= 600, "asked for 500 playouts, ran " + small.nodes());
            assertTrue(large.nodes() > small.nodes());
        }

        @Test
        @DisplayName("RAVE changes the search without breaking it")
        void raveIsOptional() {
            MonteCarloTreeSearch.Options plain = new MonteCarloTreeSearch.Options();
            plain.rave = false;

            Integer withRave = new MonteCarloTreeSearch<Integer>()
                    .bestMove(position(4, 0, 6, 1), SearchLimits.nodes(PLAYOUTS));
            Integer withoutRave = new MonteCarloTreeSearch<Integer>(plain)
                    .bestMove(position(4, 0, 6, 1), SearchLimits.nodes(PLAYOUTS));

            assertEquals(2, withRave, "the forced block must be found with RAVE");
            assertEquals(2, withoutRave, "and without it");
        }
    }

    @Nested
    @DisplayName("tree reuse")
    class Reuse {

        @Test
        @DisplayName("the subtree survives the move that was played")
        void advancingKeepsTheTree() {
            TicTacToe game = new TicTacToe();
            MonteCarloTreeSearch<Integer> engine = new MonteCarloTreeSearch<>();

            Integer first = engine.bestMove(game, SearchLimits.nodes(2000));
            game.play(first);
            engine.advance(first);

            assertNotNull(engine.root(), "the subtree under the played move should be kept");
            assertEquals(game.hash(), engine.root().hash(),
                    "the retained root must be the position actually on the board");
        }

        @Test
        @DisplayName("a tree from another position is discarded rather than trusted")
        void aMismatchedTreeIsThrownAway() {
            // Reusing a tree built for a different position would be catastrophic and silent:
            // the statistics would be about moves that are not even legal here.
            MonteCarloTreeSearch<Integer> engine = new MonteCarloTreeSearch<>();
            engine.search(new TicTacToe(), SearchLimits.nodes(2000));

            TicTacToe elsewhere = position(4, 0, 6);
            Integer move = engine.bestMove(elsewhere, SearchLimits.nodes(2000));

            assertTrue(elsewhere.legalMoves().contains(move),
                    "the engine returned " + move + ", which is not legal in the position it "
                            + "was asked about");
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Won, drawn or lost, ignoring how long it takes. */
    private static int category(int score) {
        int threshold = SearchResult.WIN_SCORE - 1000;
        return score > threshold ? 1 : score < -threshold ? -1 : 0;
    }

    private static String describe(int score) {
        return switch (category(score)) {
            case 1 -> "won position";
            case -1 -> "lost position";
            default -> "drawn position";
        };
    }

    private static MonteCarloTreeSearch<Integer> seeded(long seed) {
        MonteCarloTreeSearch.Options options = new MonteCarloTreeSearch.Options();
        options.seed = seed;
        return new MonteCarloTreeSearch<>(options);
    }

    private static TicTacToe position(int... cells) {
        TicTacToe game = new TicTacToe();
        for (int cell : cells) {
            game.play(cell);
        }
        return game;
    }

    private static List<Game<Integer>> positions(int count) {
        List<Game<Integer>> positions = new ArrayList<>();
        Random random = new Random(77);

        while (positions.size() < count) {
            TicTacToe game = new TicTacToe();
            int plies = random.nextInt(6);
            for (int i = 0; i < plies && !game.isTerminal(); i++) {
                List<Integer> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
            }
            if (!game.isTerminal()) {
                positions.add(game);
            }
        }
        return positions;
    }
}
