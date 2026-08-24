package com.zugzwang.core;

import java.util.List;
import java.util.Random;

/**
 * A two-player, perfect-information, deterministic, strictly alternating game.
 *
 * <p>Everything in this engine -- alpha-beta, Monte Carlo tree search, the opening book, the
 * retrograde tablebase builder, the arena -- is written against this interface and nothing
 * else. Chess, draughts, Othello, Go, Connect Four and tic-tac-toe are then just
 * implementations, and a new game becomes playable by every algorithm here the moment it
 * satisfies the contract below.
 *
 * <h2>Why the state is mutable</h2>
 *
 * <p>The obvious functional design -- {@code Game play(M move)} returning a new position --
 * is much easier to reason about and is the wrong choice here. Alpha-beta visits millions of
 * nodes per second and spends its entire life on a single root-to-leaf path; copying a chess
 * position at every node costs more than everything else the search does put together. So a
 * game is a mutable object with {@link #play} and {@link #undo}, the search walks down and
 * back up, and {@link #copy} exists for the places that genuinely need an independent
 * position.
 *
 * <p>The price is a real obligation on implementations: {@code play} followed by {@code undo}
 * must restore the position <em>exactly</em>, including the hash, the side to move, and every
 * piece of irreversible state -- castling rights, the en passant square, the halfmove clock,
 * a Go ko point. This is easy to get almost right and it fails silently, so every game here
 * is covered by a test that plays a long random line, undoes all of it, and compares against
 * a snapshot of the original.
 *
 * <h2>Passing</h2>
 *
 * <p>Othello and Go allow a player to have no move, or to choose not to move, without the
 * game ending -- unlike chess, where having no move ends it. Rather than a special case in
 * the search, those games return a pass among their legal moves, which keeps the alternation
 * invariant that every algorithm here relies on.
 *
 * @param <M> the move type, which must be immutable and implement value equality, because
 *            moves are used as map keys in the opening book and in the transposition table's
 *            best-move slot.
 */
public interface Game<M> {

    /** A short, stable identifier: {@code "chess"}, {@code "go"}, {@code "othello"}. */
    String name();

    /** The player to move. Undefined once {@link #outcome()} reports the game finished. */
    Player sideToMove();

    /**
     * Every legal move in the current position.
     *
     * <p>Empty exactly when the game is over. A game where a player may be unable to move
     * without the game ending must return a pass move here, never an empty list.
     */
    List<M> legalMoves();

    /** Applies a legal move. Behaviour is undefined for a move not in {@link #legalMoves()}. */
    void play(M move);

    /** Reverses the most recent {@link #play}, restoring the position exactly. */
    void undo();

    /** How the game stands: ongoing, a win, or a draw, with the rule that decided it. */
    Outcome outcome();

    /**
     * A Zobrist hash of the position, maintained incrementally.
     *
     * <p>Must distinguish everything that affects legality or value -- the side to move
     * above all. Two positions with identical pieces but different players to move are
     * different positions, and a hash that conflates them makes the transposition table
     * return one side's evaluation to the other, which shows up as a search that plays
     * beautifully and then hangs a queen.
     */
    long hash();

    /** An independent copy at the current position. The copy need not carry the undo history. */
    Game<M> copy();

    /**
     * A static evaluation from the point of view of the player to move, in units where 100
     * is roughly "one pawn" for that game.
     *
     * <p>Side-to-move relative rather than absolute, so that negamax needs no sign juggling
     * and so that an evaluation function cannot accidentally be asked "for whom?".
     */
    int evaluate();

    /** The number of plies played from the position this object started at. */
    int ply();

    /** A human-readable board. */
    String render();

    /** This game's notation for a move: {@code "e4"}, {@code "d3"}, {@code "11-15"}. */
    String describe(M move);

    /** Parses this game's notation. Returns {@code null} if no legal move matches. */
    M parse(String text);

    /** The name this game gives a player: white/black, black/white, X/O. */
    default String label(Player player) {
        return player == Player.FIRST ? "first" : "second";
    }

    /** True once the game has ended. */
    default boolean isTerminal() {
        return outcome().finished();
    }

    /**
     * A hint for move ordering: higher is searched earlier.
     *
     * <p>Ordering is not a nicety in alpha-beta, it is the whole algorithm. With perfect
     * ordering the tree searched is the square root of the full tree; with random ordering
     * the pruning is worth almost nothing. Captures first is the cheapest useful hint a game
     * can give, and a game that has nothing to say simply says nothing.
     */
    default int orderingHint(M move) {
        return 0;
    }

    /**
     * A single move for a random playout, chosen from the legal moves.
     *
     * <p>Overridable because the default allocates the whole move list to pick one element
     * from it, and a Monte Carlo playout does that thousands of times per second. A game with
     * a cheap way to sample -- or a playout policy less blind than uniform random -- should
     * say so here.
     */
    default M randomMove(Random random) {
        List<M> moves = legalMoves();
        return moves.isEmpty() ? null : moves.get(random.nextInt(moves.size()));
    }

    /**
     * An upper bound on how many plies the game can still last, or {@code -1} if unbounded.
     *
     * <p>Used to cut off runaway playouts. Othello and Connect Four are bounded by the empty
     * squares; chess and Go are not usefully bounded at all, and say so.
     */
    default int remainingPlyBound() {
        return -1;
    }
}
