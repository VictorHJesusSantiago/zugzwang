package com.zugzwang.match;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.othello.Othello;
import com.zugzwang.games.tictactoe.TicTacToe;
import com.zugzwang.search.Engine;
import com.zugzwang.search.RandomEngine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
import com.zugzwang.search.mcts.MonteCarloTreeSearch;
import com.zugzwang.search.minimax.AlphaBeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArenaTest {

    @Nested
    @DisplayName("running a match")
    class Running {

        @Test
        @DisplayName("a real engine beats a random one convincingly")
        void searchBeatsRandom() {
            // The lowest bar there is, and the most useful one. An engine that fails to
            // dominate random play has something structurally wrong -- a sign error, a broken
            // evaluation, the wrong side to move -- and that is far easier to read than a
            // narrow loss to a strong opponent.
            MatchResult<Integer> result = new Arena<Integer>(Othello::new)
                    .limits(SearchLimits.nodes(3000))
                    .openingPlies(2)
                    .seed(4)
                    .play(new AlphaBeta<>(), new RandomEngine<>(9), 20);

            assertEquals(20, result.total());
            assertTrue(result.score() > 0.85,
                    "a searching engine should overwhelm random play, but scored only "
                            + result.score() * 100 + "%");
        }

        @Test
        @DisplayName("both engines play each colour the same number of times")
        void coloursAlternate() {
            // Every game here favours one side. A match where one engine always moves first
            // measures that advantage at least as much as it measures the engines.
            CountingEngine first = new CountingEngine("first");
            CountingEngine second = new CountingEngine("second");

            new Arena<Integer>(TicTacToe::new)
                    .limits(SearchLimits.nodes(1))
                    .openingPlies(0)
                    .play(first, second, 10);

            assertEquals(first.movedFirst, second.movedFirst,
                    "each engine should have opened the same number of games, but it was "
                            + first.movedFirst + " against " + second.movedFirst);
            assertTrue(first.movedFirst > 0);
        }

        @Test
        @DisplayName("an odd number of games is rounded up, not truncated")
        void matchesAreEven() {
            MatchResult<Integer> result = new Arena<Integer>(TicTacToe::new)
                    .limits(SearchLimits.nodes(50))
                    .play(new RandomEngine<>(1), new RandomEngine<>(2), 7);

            assertEquals(8, result.total(),
                    "seven games cannot be split evenly between two colours");
        }

        @Test
        @DisplayName("an engine that returns an illegal move stops the match")
        void cheatingIsCaught() {
            // Playing it anyway would corrupt the position and turn one engine's bug into
            // meaningless results for both.
            Engine<Integer> broken = new Engine<>() {
                @Override
                public String name() {
                    return "broken";
                }

                @Override
                public SearchResult<Integer> search(Game<Integer> game, SearchLimits limits) {
                    return new SearchResult<>(99, 0, 0, 0, 1, List.of(), name());
                }
            };

            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> new Arena<Integer>(TicTacToe::new)
                            .limits(SearchLimits.nodes(10))
                            .play(broken, new RandomEngine<>(1), 2));

            assertTrue(failure.getMessage().contains("illegal"), failure.getMessage());
        }

        @Test
        @DisplayName("two perfect players draw every game")
        void perfectPlayIsDrawn() {
            MatchResult<Integer> result = new Arena<Integer>(TicTacToe::new)
                    .limits(SearchLimits.depth(9))
                    .openingPlies(2)
                    .seed(11)
                    .play(new AlphaBeta<>(), new AlphaBeta<>(), 10);

            // The random opening plies can hand one side a won position, so not every game
            // has to be drawn -- but neither engine may ever lose a position it was given
            // level, and across ten games the score has to come out even.
            assertEquals(0.5, result.score(), 1e-9,
                    "two exhaustive searches playing the same openings from both sides must "
                            + "score exactly level: " + result.summary());
        }
    }

    @Nested
    @DisplayName("reporting")
    class Reporting {

        @Test
        @DisplayName("an even score is zero Elo")
        void levelIsZero() {
            MatchResult<Integer> result =
                    new MatchResult<>("a", "b", 10, 0, 10, List.of());
            assertEquals(0.0, result.elo(), 1e-6);
        }

        @Test
        @DisplayName("winning more means a higher rating")
        void winningRates() {
            MatchResult<Integer> ahead = new MatchResult<>("a", "b", 15, 0, 5, List.of());
            MatchResult<Integer> behind = new MatchResult<>("a", "b", 5, 0, 15, List.of());

            assertTrue(ahead.elo() > 100);
            assertEquals(ahead.elo(), -behind.elo(), 1e-6);
        }

        @Test
        @DisplayName("the interval narrows as more games are played")
        void moreGamesMeansMoreConfidence() {
            MatchResult<Integer> few = new MatchResult<>("a", "b", 11, 0, 9, List.of());
            MatchResult<Integer> many = new MatchResult<>("a", "b", 1100, 0, 900, List.of());

            assertEquals(few.score(), many.score(), 1e-9, "the same score either way");
            assertTrue(many.eloInterval() < few.eloInterval() / 5,
                    "a hundred times the games should shrink the interval by about ten");
        }

        @Test
        @DisplayName("a narrow result is reported as not significant")
        void narrowResultsAreNotOversold() {
            // Fifty-five to forty-five in a hundred games looks like a clear result and is
            // not. Reporting an Elo difference without saying so is how an engine author
            // convinces themselves that a change helped.
            MatchResult<Integer> narrow = new MatchResult<>("a", "b", 55, 0, 45, List.of());

            assertTrue(narrow.elo() > 0, "the point estimate does favour the first engine");
            assertTrue(!narrow.significant(),
                    "but it is well inside the noise, and the summary should say so: "
                            + narrow.summary());
            assertTrue(narrow.summary().contains("play more games"));
        }

        @Test
        @DisplayName("a clean sweep is reported as a floor, not as infinite strength")
        void sweepsAreHandled() {
            MatchResult<Integer> sweep = new MatchResult<>("a", "b", 20, 0, 0, List.of());

            assertTrue(Double.isInfinite(sweep.elo()));
            assertTrue(sweep.summary().contains("floor"),
                    "an infinite number in a report is not useful: " + sweep.summary());
        }
    }

    @Nested
    @DisplayName("what the games show")
    class Strength {

        @Test
        @DisplayName("Monte Carlo search also beats random play")
        void mctsIsAlsoAnEngine() {
            MatchResult<Integer> result = new Arena<Integer>(Othello::new)
                    .limits(SearchLimits.nodes(500))
                    .openingPlies(2)
                    .seed(6)
                    .play(new MonteCarloTreeSearch<>(), new RandomEngine<>(3), 6);

            assertTrue(result.score() > 0.75,
                    "playouts alone should still beat no search at all: " + result.summary());
        }
    }

    /** Counts how often it was the engine to move first. */
    private static final class CountingEngine implements Engine<Integer> {

        private final String name;
        private int movedFirst;
        private boolean seenThisGame;

        CountingEngine(String name) {
            this.name = name;
        }

        @Override
        public String name() {
            return name;
        }

        @Override
        public void reset() {
            seenThisGame = false;
        }

        @Override
        public SearchResult<Integer> search(Game<Integer> game, SearchLimits limits) {
            if (!seenThisGame) {
                seenThisGame = true;
                if (game.sideToMove() == Player.FIRST && game.ply() == 0) {
                    movedFirst++;
                }
            }
            List<Integer> moves = game.legalMoves();
            return new SearchResult<>(moves.get(0), 0, 0, 1, 1, List.of(), name);
        }
    }
}
