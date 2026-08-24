package com.zugzwang.search;

import com.zugzwang.core.Game;

import java.util.List;
import java.util.Random;

/**
 * Plays a legal move at random.
 *
 * <p>The baseline every other engine has to beat, and worth more than it sounds. An engine
 * that scores 60% against random has something badly wrong with it, and that is a much easier
 * signal to read than a subtle loss to a strong opponent. It also exercises the whole arena
 * and game machinery without needing a search to be correct first.
 */
public final class RandomEngine<M> implements Engine<M> {

    private final Random random;

    public RandomEngine() {
        this(0);
    }

    public RandomEngine(long seed) {
        this.random = new Random(seed);
    }

    @Override
    public String name() {
        return "random";
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return new SearchResult<>(null, 0, 0, 0, 1, List.of(), name());
        }
        M move = moves.get(random.nextInt(moves.size()));
        return new SearchResult<>(move, 0, 0, moves.size(), 1, List.of(move), name());
    }
}
