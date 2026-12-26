package com.zugzwang.search.minimax;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Unpruned negamax. Correct, slow, and the reference every other search here is measured
 * against.
 *
 * <p>This class has no transposition table, no move ordering, no cutoffs and no heuristics
 * of any kind. It visits the entire tree to the given depth and returns the exact minimax
 * value. That makes it useless in a game and invaluable in a test: alpha-beta's central
 * claim is that it returns the same value while visiting fewer nodes, and there is no way to
 * verify that claim without something that computes the value the slow way.
 *
 * <p>It is kept deliberately simple. Every line of cleverness added here would be a line
 * that could contain the same bug as the thing it is checking.
 */
public final class Minimax<M> implements Engine<M> {

    private long nodes;
    private long started;
    private long nodeLimit;
    private long timeLimitNanos;

    @Override
    public String name() {
        return "minimax";
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        started = System.nanoTime();
        nodes = 0;
        nodeLimit = limits.nodes();
        timeLimitNanos = TimeUnit.MILLISECONDS.toNanos(limits.millis());

        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return new SearchResult<>(null,
                    AlphaBeta.terminalScore(game.outcome(), game.sideToMove(), 0),
                    0, 0, 0, List.of(), name());
        }

        boolean budgeted = nodeLimit != Long.MAX_VALUE || limits.millis() != Long.MAX_VALUE;
        var best = new SearchResult<>(moves.get(0), 0, 0, 0, 0,
                List.of(moves.get(0)), name());

        // Return the last complete depth when a budget runs out. Depth-only searches
        // keep the original node counts used to compare the reference to alpha-beta.
        for (int depth = budgeted ? 1 : limits.depth(); depth <= limits.depth(); depth++) {
            try {
                best = searchDepth(game, moves, depth);
            } catch (BudgetExhausted stop) {
                break;
            }
        }

        long millis = Math.max(1, (System.nanoTime() - started) / 1_000_000);
        return new SearchResult<>(best.bestMove(), best.score(), best.depth(), nodes,
                millis, best.principalVariation(), name());
    }

    private SearchResult<M> searchDepth(Game<M> game, List<M> moves, int depth) {
        M bestMove = null;
        int best = -SearchResult.INFINITY;
        List<M> bestLine = List.of();

        for (M move : moves) {
            checkBudget();
            List<M> line = new ArrayList<>();
            game.play(move);
            int score;
            try {
                score = -negamax(game, depth - 1, 1, line);
            } finally {
                game.undo();
            }

            if (score > best) {
                best = score;
                bestMove = move;
                line.add(0, move);
                bestLine = line;
            }
        }

        return new SearchResult<>(bestMove, best, depth, nodes, 0, bestLine, name());
    }

    private int negamax(Game<M> game, int depth, int ply, List<M> line) {
        checkBudget();
        nodes++;

        Outcome outcome = game.outcome();
        if (outcome.finished()) {
            return AlphaBeta.terminalScore(outcome, game.sideToMove(), ply);
        }
        if (depth <= 0) {
            return game.evaluate();
        }

        int best = -SearchResult.INFINITY;
        for (M move : game.legalMoves()) {
            checkBudget();
            List<M> child = new ArrayList<>();
            game.play(move);
            int score;
            try {
                score = -negamax(game, depth - 1, ply + 1, child);
            } finally {
                game.undo();
            }

            if (score > best) {
                best = score;
                line.clear();
                line.add(move);
                line.addAll(child);
            }
        }
        return best;
    }

    private void checkBudget() {
        if (nodes >= nodeLimit || timeLimitNanos != Long.MAX_VALUE
                && System.nanoTime() - started >= timeLimitNanos) {
            throw new BudgetExhausted();
        }
    }

    private static final class BudgetExhausted extends RuntimeException {
        BudgetExhausted() {
            super(null, null, false, false);
        }
    }

    public long nodes() {
        return nodes;
    }
}
