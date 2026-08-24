package com.zugzwang.book;

import com.zugzwang.core.Game;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;

import java.util.List;
import java.util.Random;

/**
 * Plays from an opening book while it can, and searches once the book runs out.
 *
 * <p>Composable with anything: the fallback is another {@link Engine}, so a book in front of a
 * tablebase in front of alpha-beta is three constructor calls and the search never learns that
 * either of the other two exists.
 */
public final class BookEngine<M> implements Engine<M> {

    private final OpeningBook book;
    private final Engine<M> fallback;
    private final Random random;
    private final boolean weighted;

    private int bookMoves;
    private boolean leftBook;

    /**
     * @param weighted {@code true} to choose randomly by weight, {@code false} for the best
     *                 move every time. Weighted is right for a match, because two engines
     *                 that always play the best book move play the same game every time and a
     *                 hundred-game match measures nothing.
     */
    public BookEngine(OpeningBook book, Engine<M> fallback, boolean weighted, long seed) {
        this.book = book;
        this.fallback = fallback;
        this.weighted = weighted;
        this.random = new Random(seed);
    }

    @Override
    public String name() {
        return "book+" + fallback.name();
    }

    @Override
    public void reset() {
        fallback.reset();
        bookMoves = 0;
        leftBook = false;
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        // Once out of book, stay out. A position later in the game can collide with a book
        // position by transposition, and taking a book move there means playing an opening
        // move in a middlegame -- the move is legal, the statistics behind it are about a
        // completely different position, and it looks like a blunder because it is one.
        if (!leftBook) {
            M move = weighted ? book.randomMove(game, random) : book.bestMove(game, 1);

            if (move != null) {
                bookMoves++;
                List<OpeningBook.Entry> entries = book.entriesFor(game);
                int score = entries.isEmpty() ? 0
                        : (int) Math.round((entries.get(0).score() - 0.5) * 200);

                return new SearchResult<>(move, score, 0, 0, 1, List.of(move), "book");
            }
            leftBook = true;
        }
        return fallback.search(game, limits);
    }

    /** How many moves this engine has played straight from the book. */
    public int bookMoves() {
        return bookMoves;
    }

    public boolean inBook() {
        return !leftBook;
    }
}
