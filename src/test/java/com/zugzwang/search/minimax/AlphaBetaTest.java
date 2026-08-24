package com.zugzwang.search.minimax;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.tictactoe.TicTacToe;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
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
 * Alpha-beta is an exact algorithm, and these tests hold it to that.
 *
 * <p>Tic-tac-toe is the instrument throughout: it is small enough that unpruned minimax can
 * search it to the end in microseconds, so there is always a ground truth to compare against.
 * Every optimisation in {@link AlphaBeta} is then checked to return that same value -- which
 * is the only way to catch the failure mode these optimisations have, where the search gets
 * faster and slightly, occasionally wrong.
 */
class AlphaBetaTest {

    @Nested
    @DisplayName("agreement with unpruned minimax")
    class Exactness {

        @Test
        @DisplayName("plain alpha-beta returns the minimax value in every position")
        void plainAlphaBetaMatchesMinimax() {
            int compared = 0;
            for (Game<Integer> position : positions(300)) {
                for (int depth = 1; depth <= 4; depth++) {
                    SearchResult<Integer> reference =
                            new Minimax<Integer>().search(position, SearchLimits.depth(depth));
                    SearchResult<Integer> pruned =
                            new AlphaBeta<Integer>(AlphaBeta.Options.plain())
                                    .search(position, SearchLimits.depth(depth));

                    assertEquals(reference.score(), pruned.score(),
                            "alpha-beta disagreed with minimax at depth " + depth + ":\n"
                                    + position.render());
                    compared++;
                }
            }
            assertTrue(compared > 500, "the comparison barely ran: only " + compared + " positions");
        }

        @Test
        @DisplayName("every heuristic switched on still returns the minimax value")
        void theFullSearchMatchesMinimax() {
            for (Game<Integer> position : positions(200)) {
                for (int depth = 1; depth <= 4; depth++) {
                    SearchResult<Integer> reference =
                            new Minimax<Integer>().search(position, SearchLimits.depth(depth));
                    SearchResult<Integer> full =
                            new AlphaBeta<Integer>().search(position, SearchLimits.depth(depth));

                    assertEquals(reference.score(), full.score(),
                            "the optimised search disagreed with minimax at depth " + depth
                                    + ". One of the transposition table, killers, history, "
                                    + "principal variation search or late move reductions is "
                                    + "not value-preserving:\n" + position.render());
                }
            }
        }

        @Test
        @DisplayName("a reused engine gives the same answers as a fresh one")
        void aWarmTableDoesNotChangeTheAnswer() {
            // The transposition table survives between searches, which is the point of it and
            // also the easiest way to make a search return a stale score for a position it has
            // seen at a different depth or with a different window.
            AlphaBeta<Integer> warm = new AlphaBeta<>();

            for (Game<Integer> position : positions(150)) {
                SearchResult<Integer> fresh =
                        new AlphaBeta<Integer>().search(position, SearchLimits.depth(9));
                SearchResult<Integer> reused = warm.search(position, SearchLimits.depth(9));

                assertEquals(fresh.score(), reused.score(),
                        "an engine that had searched other positions returned a different "
                                + "score for:\n" + position.render());
            }
        }
    }

    @Nested
    @DisplayName("solving the game")
    class Solving {

        @Test
        @DisplayName("tic-tac-toe is a draw with best play")
        void theGameIsDrawn() {
            SearchResult<Integer> result =
                    new AlphaBeta<Integer>().search(new TicTacToe(), SearchLimits.depth(9));

            assertEquals(0, result.score(),
                    "searched to the end, the opening position must be exactly balanced");
            assertFalseDecisive(result);
        }

        @Test
        @DisplayName("an engine never loses to itself")
        void selfPlayIsAlwaysDrawn() {
            for (int seed = 0; seed < 20; seed++) {
                TicTacToe game = new TicTacToe();
                AlphaBeta<Integer> first = new AlphaBeta<>();
                AlphaBeta<Integer> second = new AlphaBeta<>();

                while (!game.isTerminal()) {
                    AlphaBeta<Integer> toMove =
                            game.sideToMove() == Player.FIRST ? first : second;
                    Integer move = toMove.bestMove(game, SearchLimits.depth(9));
                    assertNotNull(move);
                    game.play(move);
                }

                assertTrue(game.outcome().isDraw(),
                        "perfect play on both sides must draw, but the game ended "
                                + game.outcome() + ":\n" + game.render());
            }
        }

        @Test
        @DisplayName("a win in one is taken, and taken immediately")
        void takesTheImmediateWin() {
            // X: a3 b3, needing c3. O: b1 c1.
            TicTacToe game = position(0, 7, 1, 8);
            SearchResult<Integer> result =
                    new AlphaBeta<Integer>().search(game, SearchLimits.depth(9));

            assertEquals(2, result.bestMove(), "c3 wins on the spot");
            assertTrue(result.decisive(), "the score must be a proven win, not an estimate");
            assertEquals(1, result.distanceToEnd(), "the win is one ply away");
        }

        @Test
        @DisplayName("a threat is blocked when there is nothing better")
        void blocksTheOpponentsThreat() {
            // O: a3 b3, threatening c3. X: b2 and one harmless corner.
            TicTacToe game = position(4, 0, 6, 1);
            SearchResult<Integer> result =
                    new AlphaBeta<Integer>().search(game, SearchLimits.depth(9));

            assertEquals(2, result.bestMove(),
                    "X must occupy c3 or lose immediately; the engine chose "
                            + game.describe(result.bestMove()) + "\n" + game.render());
        }

        @Test
        @DisplayName("a faster win is preferred to a slower one")
        void prefersTheQuickerWin() {
            // The discount on distance is what makes an engine finish a won game rather than
            // shuffle. Without it, every winning move scores identically.
            TicTacToe game = position(0, 3, 1, 4);
            SearchResult<Integer> result =
                    new AlphaBeta<Integer>().search(game, SearchLimits.depth(9));

            assertTrue(result.decisive());
            assertEquals(1, result.distanceToEnd(),
                    "X wins at once with c3; a search that reported a longer win is not "
                            + "discounting by distance");
        }
    }

    @Nested
    @DisplayName("the principal variation")
    class PrincipalVariation {

        @Test
        @DisplayName("is a legal line starting with the chosen move")
        void theLineIsPlayable() {
            for (Game<Integer> position : positions(80)) {
                SearchResult<Integer> result =
                        new AlphaBeta<Integer>().search(position, SearchLimits.depth(6));

                List<Integer> line = result.principalVariation();
                assertTrue(!line.isEmpty(), "a search that found a move must report a line");
                assertEquals(result.bestMove(), line.get(0),
                        "the line must begin with the move the search recommends");

                Game<Integer> replay = position.copy();
                int played = 0;
                for (Integer move : line) {
                    assertTrue(replay.legalMoves().contains(move),
                            "ply " + played + " of the principal variation is illegal:\n"
                                    + replay.render());
                    replay.play(move);
                    played++;
                }
            }
        }
    }

    @Nested
    @DisplayName("cost")
    class Cost {

        @Test
        @DisplayName("pruning visits far fewer nodes than not pruning")
        void pruningIsWorthIt() {
            TicTacToe game = new TicTacToe();

            Minimax<Integer> reference = new Minimax<>();
            reference.search(game, SearchLimits.depth(9));

            AlphaBeta<Integer> pruned = new AlphaBeta<>();
            SearchResult<Integer> result = pruned.search(game, SearchLimits.depth(9));

            assertTrue(result.nodes() * 4 < reference.nodes(),
                    "alpha-beta searched " + result.nodes() + " nodes against minimax's "
                            + reference.nodes() + ", which is not the order-of-magnitude "
                            + "saving pruning is supposed to give");
        }

        @Test
        @DisplayName("the node limit is respected")
        void stopsAtTheNodeLimit() {
            SearchResult<Integer> result =
                    new AlphaBeta<Integer>().search(new TicTacToe(), SearchLimits.nodes(200));

            assertNotNull(result.bestMove(), "an interrupted search must still return a move");
            assertTrue(result.nodes() < 2000,
                    "asked for 200 nodes, searched " + result.nodes());
        }

        @Test
        @DisplayName("the transposition table actually hits")
        void thePositionCacheEarnsItsPlace() {
            AlphaBeta<Integer> engine = new AlphaBeta<>();
            engine.search(new TicTacToe(), SearchLimits.depth(9));

            assertTrue(engine.table().hitRate() > 0.05,
                    "a table that never hits is pure overhead; hit rate was "
                            + engine.table().hitRate());
        }
    }

    // ------------------------------------------------------------------ helpers

    private static void assertFalseDecisive(SearchResult<Integer> result) {
        assertTrue(!result.decisive(),
                "a drawn game must not report a decisive score, but reported " + result.score());
    }

    private static TicTacToe position(int... cells) {
        TicTacToe game = new TicTacToe();
        for (int cell : cells) {
            game.play(cell);
        }
        return game;
    }

    /** A spread of reachable, non-terminal positions. */
    private static List<Game<Integer>> positions(int count) {
        List<Game<Integer>> positions = new ArrayList<>();
        Random random = new Random(2024);

        while (positions.size() < count) {
            TicTacToe game = new TicTacToe();
            int plies = random.nextInt(7);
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
