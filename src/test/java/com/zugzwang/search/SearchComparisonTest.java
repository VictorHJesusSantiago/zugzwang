package com.zugzwang.search;

import com.zugzwang.games.go.Go;
import com.zugzwang.games.othello.Othello;
import com.zugzwang.match.Arena;
import com.zugzwang.match.MatchResult;
import com.zugzwang.search.mcts.MonteCarloTreeSearch;
import com.zugzwang.search.minimax.AlphaBeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Why the engine carries two search algorithms rather than the better one.
 *
 * <p>There is no better one. Alpha-beta and Monte Carlo tree search fail in opposite
 * situations, and which of them wins is decided by the game, not by the implementation:
 *
 * <ul>
 *   <li>Alpha-beta is only as good as its evaluation function. Given one -- material and
 *       squares in chess, corners and mobility in Othello -- it searches deeply and exactly
 *       and is very hard to beat.</li>
 *   <li>Monte Carlo tree search needs no evaluation at all. It plays the game out at random
 *       and counts. That is why it, and nothing else, made computers competitive at Go: the
 *       branching factor is around 250 and nobody has ever written a static evaluation for Go
 *       worth having.</li>
 * </ul>
 *
 * <p>These tests are the demonstration. The same two engines, the same budget, two games --
 * and the result reverses.
 */
class SearchComparisonTest {

    @Test
    @DisplayName("alpha-beta wins at Othello, where the evaluation is worth something")
    void alphaBetaWinsWhereItHasKnowledge() {
        MatchResult<Integer> result = new Arena<Integer>(Othello::new)
                .limits(SearchLimits.nodes(1500))
                .openingPlies(2)
                .seed(21)
                .play(new AlphaBeta<>(), new MonteCarloTreeSearch<>(), 8);

        assertTrue(result.score() > 0.7,
                "Othello has corners, mobility and a phase, and a search that knows about "
                        + "them should beat one that plays the position out at random: "
                        + result.summary());
    }

    @Test
    @DisplayName("Monte Carlo wins at Go, where there is nothing to know")
    void monteCarloWinsWhereThereIsNoEvaluation() {
        // The Go evaluation here is the current area score, which says nothing about whether
        // a group will live -- the only question that matters. Alpha-beta searching six plies
        // on a number that means nothing is worse than playing the game out and counting.
        MatchResult<Integer> result = new Arena<Integer>(() -> new Go(7))
                .limits(SearchLimits.nodes(700))
                .openingPlies(2)
                .seed(22)
                .play(new MonteCarloTreeSearch<>(), new AlphaBeta<>(), 6);

        assertTrue(result.score() > 0.7,
                "on a Go board the position of the stones tells a static evaluation almost "
                        + "nothing, and playouts should win comfortably: " + result.summary());
    }
}
