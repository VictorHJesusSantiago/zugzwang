package com.zugzwang.search;

/**
 * What a search is allowed to spend.
 *
 * <p>Searches that enumerate the move tree use depth as a limit. Monte Carlo search
 * uses the node budget as a playout count and defaults to one second when neither a
 * playout count nor a time budget is given.
 */
public record SearchLimits(int depth, long nodes, long millis) {

    public static final int MAX_DEPTH = 128;

    public SearchLimits {
        if (depth < 0 || depth > MAX_DEPTH || nodes < 0 || millis < 0) {
            throw new IllegalArgumentException(
                    "depth must be between 0 and " + MAX_DEPTH + "; other limits cannot be negative");
        }
        if (depth == 0) {
            depth = MAX_DEPTH;
        }
        if (nodes == 0) {
            nodes = Long.MAX_VALUE;
        }
        if (millis == 0) {
            millis = Long.MAX_VALUE;
        }
    }

    public static SearchLimits depth(int depth) {
        return new SearchLimits(depth, 0, 0);
    }

    public static SearchLimits nodes(long nodes) {
        return new SearchLimits(0, nodes, 0);
    }

    public static SearchLimits time(long millis) {
        return new SearchLimits(0, 0, millis);
    }

    public static SearchLimits of(int depth, long millis) {
        return new SearchLimits(depth, 0, millis);
    }

    public boolean bounded() {
        return depth < MAX_DEPTH || nodes < Long.MAX_VALUE || millis < Long.MAX_VALUE;
    }
}
