package com.zugzwang.tablebase;

import com.zugzwang.core.Game;

/**
 * A finite, enumerable set of positions that can be solved exhaustively.
 *
 * <p>A tablebase is not a search. It is the answer to every position in a class, computed
 * once, backwards from the positions whose value is already known. Given one, an engine plays
 * that part of the game perfectly and instantly, and -- more usefully -- knows exactly how
 * many moves the win takes, which no heuristic search can tell it.
 *
 * <h2>The one requirement</h2>
 *
 * <p>The domain must be <b>closed</b>: every legal move from a position in the domain must
 * lead to another position in the domain, or to a position that is already over. This is the
 * whole contract and it is easy to violate.
 *
 * <p>King and rook against king is closed: the only thing that can change the material is the
 * rook being captured, and king against king is immediately a draw by insufficient material,
 * which is terminal. King and <em>pawn</em> against king is not closed at all -- the pawn
 * promotes, and the position becomes king and queen against king, which is a different domain
 * entirely. A solver run on an unclosed domain does not fail; it silently treats the escaping
 * positions as unreachable and reports confident, wrong answers.
 *
 * @param <M> the move type of the game being solved
 */
public interface TablebaseDomain<M> {

    /** A short name, used for the file the table is written to. */
    String name();

    /** The number of indices. Not every index need be a legal position. */
    int size();

    /**
     * The position at an index, or {@code null} if the index does not encode a legal one.
     *
     * <p>Most encodings have holes -- two pieces on the same square, kings standing next to
     * each other, a side to move whose opponent is already in check. Returning {@code null}
     * for those is expected and is much simpler than devising a dense encoding.
     */
    Game<M> position(int index);

    /** The index of a position, or {@code -1} if it lies outside this domain. */
    int index(Game<M> game);

    /** A one-line description for the solver's log. */
    default String describe() {
        return name() + " (" + size() + " indices)";
    }
}
