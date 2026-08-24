package com.zugzwang.search.minimax;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;

import java.util.ArrayList;
import java.util.List;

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

    @Override
    public String name() {
        return "minimax";
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        long started = System.nanoTime();
        nodes = 0;

        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return new SearchResult<>(null,
                    AlphaBeta.terminalScore(game.outcome(), game.sideToMove(), 0),
                    0, 0, 0, List.of(), name());
        }

        M bestMove = null;
        int best = -SearchResult.INFINITY;
        List<M> bestLine = List.of();

        for (M move : moves) {
            List<M> line = new ArrayList<>();
            game.play(move);
            int score = -negamax(game, limits.depth() - 1, 1, line);
            game.undo();

            if (score > best) {
                best = score;
                bestMove = move;
                line.add(0, move);
                bestLine = line;
            }
        }

        long millis = Math.max(1, (System.nanoTime() - started) / 1_000_000);
        return new SearchResult<>(bestMove, best, limits.depth(), nodes, millis, bestLine, name());
    }

    private int negamax(Game<M> game, int depth, int ply, List<M> line) {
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
            List<M> child = new ArrayList<>();
            game.play(move);
            int score = -negamax(game, depth - 1, ply + 1, child);
            game.undo();

            if (score > best) {
                best = score;
                line.clear();
                line.add(move);
                line.addAll(child);
            }
        }
        return best;
    }

    public long nodes() {
        return nodes;
    }
}
