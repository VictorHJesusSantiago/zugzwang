package com.zugzwang.search;

import com.zugzwang.core.Game;

/**
 * Something that picks a move.
 *
 * <p>Alpha-beta, Monte Carlo tree search, a tablebase probe, a book move, a random mover and
 * any combination of them all satisfy this, which is what lets the arena play any of them
 * against any other on any game without knowing what it is holding.
 */
public interface Engine<M> {

    /** A name for logs and tournament tables. */
    String name();

    /**
     * Chooses a move in the given position.
     *
     * <p>The game is left exactly as it was found: an engine may play and undo moves freely
     * while thinking, but must not leave the caller's position changed.
     */
    SearchResult<M> search(Game<M> game, SearchLimits limits);

    /** Discards anything remembered from previous searches. */
    default void reset() {
    }

    /** Convenience for callers that only want the move. */
    default M bestMove(Game<M> game, SearchLimits limits) {
        return search(game, limits).bestMove();
    }
}
