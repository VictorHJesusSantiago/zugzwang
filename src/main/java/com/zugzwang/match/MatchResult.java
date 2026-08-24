package com.zugzwang.match;

import com.zugzwang.core.Outcome;

import java.util.List;

/**
 * The result of a match, with an Elo estimate and -- more importantly -- how much to trust it.
 *
 * <p>The error bar is the part that matters. A hundred-game match won 55 to 45 sounds like a
 * clear result and is not: the interval around it comfortably includes zero, and running the
 * same match again with a different seed can easily reverse it. Reporting an Elo difference
 * without an interval is how engine authors convince themselves that a change helped.
 */
public record MatchResult<M>(
        String firstEngine,
        String secondEngine,
        int firstWins,
        int draws,
        int secondWins,
        List<GameRecord<M>> games) {

    /** One game, kept only when the arena was asked to record moves. */
    public record GameRecord<M>(List<M> moves, Outcome outcome, String finalPosition) {
    }

    public int total() {
        return firstWins + draws + secondWins;
    }

    /** The first engine's score, counting a draw as half. */
    public double score() {
        int total = total();
        return total == 0 ? 0.5 : (firstWins + 0.5 * draws) / total;
    }

    /**
     * The Elo difference implied by the score.
     *
     * <p>The standard logistic conversion. It has no opinion about how many games were played,
     * which is exactly why {@link #eloInterval()} exists beside it: a 100% score converts to
     * an infinite rating difference whether it came from two games or two thousand.
     */
    public double elo() {
        double score = score();
        if (score <= 0.0) {
            return Double.NEGATIVE_INFINITY;
        }
        if (score >= 1.0) {
            return Double.POSITIVE_INFINITY;
        }
        return -400.0 * Math.log10(1.0 / score - 1.0);
    }

    /**
     * A rough 95% interval on the Elo estimate, in points either side.
     *
     * <p>Derived from the standard error of the score, propagated through the logistic curve.
     * "Rough" because it treats the games as independent Bernoulli trials, which two engines
     * playing from a shared set of openings are not quite. It is the right order of magnitude,
     * and the order of magnitude is the point: it is what says whether a fifty-five to
     * forty-five result means anything at all.
     */
    public double eloInterval() {
        int total = total();
        if (total < 2) {
            return Double.POSITIVE_INFINITY;
        }

        double score = score();
        // Variance of the per-game score, with draws contributing nothing to the spread.
        double variance = (firstWins * Math.pow(1 - score, 2)
                + draws * Math.pow(0.5 - score, 2)
                + secondWins * Math.pow(0 - score, 2)) / total;
        double standardError = Math.sqrt(variance / total);

        double low = clamp(score - 1.96 * standardError);
        double high = clamp(score + 1.96 * standardError);
        return (eloOf(high) - eloOf(low)) / 2;
    }

    private static double clamp(double score) {
        return Math.max(0.001, Math.min(0.999, score));
    }

    private static double eloOf(double score) {
        return -400.0 * Math.log10(1.0 / score - 1.0);
    }

    /** True when the interval does not straddle zero, so the difference is worth believing. */
    public boolean significant() {
        double elo = elo();
        return Double.isFinite(elo) && Math.abs(elo) > eloInterval();
    }

    public String summary() {
        StringBuilder text = new StringBuilder();
        text.append(String.format("%s vs %s: +%d =%d -%d out of %d (%.1f%%)%n",
                firstEngine, secondEngine, firstWins, draws, secondWins, total(), score() * 100));

        double elo = elo();
        if (!Double.isFinite(elo)) {
            text.append(String.format("  a clean sweep in %d games, which is a floor on the "
                    + "difference rather than a measurement of it%n", total()));
        } else {
            text.append(String.format("  Elo %+.0f +/- %.0f -- %s%n", elo, eloInterval(),
                    significant()
                        ? "a real difference at this sample size"
                        : "not distinguishable from equal strength; play more games"));
        }
        return text.toString();
    }
}
