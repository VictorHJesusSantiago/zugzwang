package com.zugzwang.search;

/**
 * What a search is allowed to spend.
 *
 * <p>All three limits apply at once and the first one reached ends the search. Depth alone
 * is not enough for a tournament and time alone is not enough for a test -- a test needs a
 * search that returns the same answer on a slow machine as on a fast one, which only a node
 * or depth limit gives.
 */
public record SearchLimits(int depth, long nodes, long millis) {

    public static final int MAX_DEPTH = 128;

    public SearchLimits {
        if (depth <= 0) {
            depth = MAX_DEPTH;
        }
        if (nodes <= 0) {
            nodes = Long.MAX_VALUE;
        }
        if (millis <= 0) {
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
