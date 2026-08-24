package com.zugzwang.tablebase;

import com.zugzwang.core.Game;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;

import java.util.ArrayList;
import java.util.List;

/**
 * An engine that plays a solved endgame perfectly and defers everything else.
 *
 * <p>Wraps another engine and consults the table first. When the position is in the table the
 * answer is exact, instant, and better than any search: it knows not merely that the position
 * is won but the shortest forced win, which matters more than it sounds. A search that knows
 * only "winning" will happily make progress-free moves in a won endgame, and the fifty-move
 * rule turns that into a draw.
 */
public final class TablebaseEngine<M> implements Engine<M> {

    private final Tablebase table;
    private final TablebaseDomain<M> domain;
    private final Engine<M> fallback;

    private long probes;
    private long hits;

    public TablebaseEngine(Tablebase table, TablebaseDomain<M> domain, Engine<M> fallback) {
        this.table = table;
        this.domain = domain;
        this.fallback = fallback;
    }

    @Override
    public String name() {
        return fallback == null ? "tablebase" : "tablebase+" + fallback.name();
    }

    @Override
    public void reset() {
        if (fallback != null) {
            fallback.reset();
        }
        probes = 0;
        hits = 0;
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        probes++;
        Tablebase.Entry entry = table.probe(domain, game);

        if (entry != null) {
            hits++;
            long started = System.nanoTime();

            M move = RetrogradeSolver.bestMove(table, domain, game);
            int score = entry.isWin() ? SearchResult.WIN_SCORE - entry.distance()
                    : entry.isLoss() ? -(SearchResult.WIN_SCORE - entry.distance())
                    : 0;

            return new SearchResult<>(move, score, entry.distance(), 1,
                    Math.max(1, (System.nanoTime() - started) / 1_000_000),
                    principalVariation(game), name());
        }

        if (fallback == null) {
            List<M> moves = game.legalMoves();
            return new SearchResult<>(moves.isEmpty() ? null : moves.get(0), 0, 0, 0, 1,
                    List.of(), name());
        }
        return fallback.search(game, limits);
    }

    /**
     * Plays the whole win out, straight from the table.
     *
     * <p>Worth having for its own sake: a principal variation that ends in mate at exactly the
     * distance the table promised is a complete, independent check that the distances are
     * consistent with the moves.
     */
    private List<M> principalVariation(Game<M> game) {
        List<M> line = new ArrayList<>();
        int played = 0;

        while (!game.isTerminal() && played < 200) {
            M move = RetrogradeSolver.bestMove(table, domain, game);
            if (move == null) {
                break;
            }
            line.add(move);
            game.play(move);
            played++;
        }
        for (int i = 0; i < played; i++) {
            game.undo();
        }
        return line;
    }

    public long probes() {
        return probes;
    }

    public long hits() {
        return hits;
    }
}
