package com.zugzwang.core;

/**
 * One of the two players in a strictly alternating two-player game.
 *
 * <p>Deliberately not named after any one game's colours. Chess calls them white and black,
 * Go calls them black and white -- with black moving first, the opposite of chess -- and
 * Othello agrees with Go. A shared engine that hardcoded "white moves first" would be wrong
 * for half the games it supports, so the abstraction names them by turn order and lets each
 * game supply its own labels through {@link Game#label(Player)}.
 */
public enum Player {

    /** The player who moves from the initial position. */
    FIRST,

    /** The player who replies. */
    SECOND;

    public Player opponent() {
        return this == FIRST ? SECOND : FIRST;
    }

    /** {@code +1} for {@link #FIRST}, {@code -1} for {@link #SECOND}. */
    public int sign() {
        return this == FIRST ? 1 : -1;
    }

    /** The index of this player, for arrays indexed by side. */
    public int index() {
        return this == FIRST ? 0 : 1;
    }

    public static Player of(int index) {
        return index == 0 ? FIRST : SECOND;
    }
}
