package com.zugzwang.search;

import java.util.List;

/**
 * What a search found, and what it cost.
 *
 * <p>The principal variation is included because it is the cheapest available check on
 * whether a search is working. A search that reports a good score but a principal variation
 * where the second move is illegal, or where the line ends two plies in at depth twelve, has
 * a broken transposition table -- and the score alone would never have shown it.
 */
public record SearchResult<M>(
        M bestMove,
        int score,
        int depth,
        long nodes,
        long millis,
        List<M> principalVariation,
        String engine) {

    /** A score at or beyond this magnitude is a forced win or loss, not a heuristic. */
    public static final int WIN_SCORE = 1_000_000;

    /** Comfortably beyond any real score, for the initial alpha-beta window. */
    public static final int INFINITY = 2_000_000;

    /** True if the score is a proven win or loss rather than an estimate. */
    public boolean decisive() {
        return Math.abs(score) > WIN_SCORE - SearchLimits.MAX_DEPTH * 2;
    }

    /**
     * Plies to the end of the game if the score is decisive, otherwise {@code -1}.
     *
     * <p>Distance is recovered from the score because that is how it was encoded: a win is
     * scored {@code WIN_SCORE - ply}, so that a mate in three is worth more than a mate in
     * five and the search prefers to finish rather than to shuffle in a won position.
     */
    public int distanceToEnd() {
        return decisive() ? WIN_SCORE - Math.abs(score) : -1;
    }

    public long nodesPerSecond() {
        return millis <= 0 ? nodes * 1000 : nodes * 1000 / millis;
    }

    public String describeScore() {
        if (!decisive()) {
            return String.format("%+.2f", score / 100.0);
        }
        int plies = distanceToEnd();
        return (score > 0 ? "win in " : "loss in ") + plies + " ply";
    }
}
