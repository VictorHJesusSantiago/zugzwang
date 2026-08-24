package com.zugzwang.core;

import java.util.Objects;

/**
 * How a game ended, or that it has not.
 *
 * <p>A draw carries no winner and a win carries exactly one, which is why this is a small
 * value type rather than a bare {@code Player} field where {@code null} would have to mean
 * two different things -- "drawn" and "still going" -- and every caller would have to
 * remember which.
 */
public record Outcome(Status status, Player winner, String reason) {

    public enum Status { ONGOING, WIN, DRAW }

    private static final Outcome ONGOING = new Outcome(Status.ONGOING, null, "");

    public Outcome {
        Objects.requireNonNull(status, "status");
        if (status == Status.WIN && winner == null) {
            throw new IllegalArgumentException("a win needs a winner");
        }
        if (status != Status.WIN && winner != null) {
            throw new IllegalArgumentException("only a win has a winner, not " + status);
        }
        reason = reason == null ? "" : reason;
    }

    public static Outcome ongoing() {
        return ONGOING;
    }

    public static Outcome win(Player winner, String reason) {
        return new Outcome(Status.WIN, winner, reason);
    }

    public static Outcome draw(String reason) {
        return new Outcome(Status.DRAW, null, reason);
    }

    public boolean finished() {
        return status != Status.ONGOING;
    }

    public boolean isDraw() {
        return status == Status.DRAW;
    }

    /**
     * The result from {@code player}'s point of view: {@code 1.0} for a win, {@code 0.0} for
     * a loss, {@code 0.5} for a draw.
     *
     * <p>This is the scale Monte Carlo tree search averages over, and the reason it is a
     * double rather than an int: a node's value is the mean of its playouts, and a draw has
     * to sit exactly between the two outcomes or the search develops a preference between
     * losing and drawing that the rules of the game do not support.
     */
    public double score(Player player) {
        if (!finished()) {
            throw new IllegalStateException("the game has not finished");
        }
        if (status == Status.DRAW) {
            return 0.5;
        }
        return winner == player ? 1.0 : 0.0;
    }

    @Override
    public String toString() {
        return switch (status) {
            case ONGOING -> "ongoing";
            case DRAW -> reason.isEmpty() ? "draw" : "draw (" + reason + ")";
            case WIN -> winner + " wins" + (reason.isEmpty() ? "" : " (" + reason + ")");
        };
    }
}
