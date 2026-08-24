package com.zugzwang.search;

import java.util.List;

/**
 * An optional capability: a game that can distinguish quiet moves from violent ones.
 *
 * <p>Fixed-depth search has a structural flaw known as the horizon effect. Stop the search
 * after a capture and the position is scored a pawn up; the recapture was one ply beyond the
 * horizon, and the engine walks into it happily every time. The cure is to keep searching
 * past the nominal depth until the position is quiet, which requires knowing what "quiet"
 * means -- and that is a question only the game can answer.
 *
 * <p>Chess answers it with captures and promotions. Othello and Go do not answer it at all:
 * every Othello move flips discs, so there is no quiet move to reach, and quiescence search
 * on such a game would never terminate. Those games simply do not implement this interface
 * and the search skips the whole mechanism.
 */
public interface Tactical<M> {

    /**
     * The moves that make the position unquiet -- captures, promotions, and nothing else.
     *
     * <p>Must be a subset of the legal moves. Including quiet moves here makes quiescence
     * search explode, because the set of quiet moves does not shrink as it is explored.
     */
    List<M> noisyMoves();

    /**
     * True when the side to move is under a threat it must answer, such as being in check.
     *
     * <p>Two things depend on it: quiescence must not stand pat while in check, since the
     * "do nothing" option being scored is not actually available; and the main search extends
     * such lines, because a forcing sequence is cheap to search and expensive to miss.
     */
    boolean forced();

    /**
     * True if a null move -- passing the turn -- is a safe assumption here.
     *
     * <p>Null move pruning reasons that if a player can skip their turn entirely and the
     * position is still winning, the real move will be at least as good, so the branch can be
     * cut. The reasoning fails precisely in {@code zugzwang}: positions where every available
     * move makes things worse and passing would be a relief. Those are common in king and
     * pawn endgames and rare elsewhere, so a game must say when it believes it is safe --
     * conventionally, when the side to move is not in check and still has a piece.
     */
    default boolean nullMoveSafe() {
        return false;
    }

    /** Passes the turn without making a move. Only called when {@link #nullMoveSafe()} holds. */
    default void playNull() {
        throw new UnsupportedOperationException("this game cannot pass");
    }

    /** Reverses {@link #playNull()}. */
    default void undoNull() {
        throw new UnsupportedOperationException("this game cannot pass");
    }
}
