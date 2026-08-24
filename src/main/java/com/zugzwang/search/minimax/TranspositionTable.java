package com.zugzwang.search.minimax;

import com.zugzwang.search.SearchResult;

/**
 * A fixed-size, lossy cache of positions the search has already evaluated.
 *
 * <p>The same position is reached by many move orders -- that is what "transposition" means
 * -- and in chess the great majority of nodes at depth eight or more are repeats. Caching
 * them is worth more than any other single optimisation in this package.
 *
 * <h2>Why entries are allowed to be wrong</h2>
 *
 * <p>The table is direct-mapped, so two positions can collide, and a collision returns the
 * wrong position's score. It is not guarded with a full key comparison alone -- it is, but
 * only 64 bits -- and the standard reasoning applies: with a few million entries and a good
 * Zobrist hash, a collision that also survives the full-key check is rare enough that the
 * search's own error bars are wider. This is a deliberate trade, not an oversight, and it is
 * why the score stored is never trusted to <em>end</em> a search at the root.
 *
 * <h2>Bounds, not values</h2>
 *
 * <p>An alpha-beta score is usually not the true value of a position. When the search fails
 * high it has proved only that the value is <em>at least</em> what it returned; when it
 * fails low, only that it is at most that. Storing those as if they were exact is the classic
 * way to make a transposition table actively harmful, so each entry records which of the
 * three it is, and a probe only cuts off when the bound it holds actually settles the current
 * window.
 */
public final class TranspositionTable {

    public static final byte EXACT = 0;
    public static final byte LOWER_BOUND = 1;
    public static final byte UPPER_BOUND = 2;

    private final int mask;
    private final long[] keys;
    private final int[] scores;
    private final Object[] moves;
    private final byte[] depths;
    private final byte[] flags;
    private final byte[] ages;

    private byte generation;
    private long hits;
    private long probes;
    private long stores;
    private long used;

    /** @param megabytes approximate footprint; rounded down to a power of two of entries */
    public TranspositionTable(int megabytes) {
        // 8 (key) + 4 (score) + 8 (move reference) + 3 (bytes) rounded to 32 bytes per entry.
        int entries = Integer.highestOneBit(Math.max(1024, megabytes * 1024 * 1024 / 32));
        this.mask = entries - 1;
        this.keys = new long[entries];
        this.scores = new int[entries];
        this.moves = new Object[entries];
        this.depths = new byte[entries];
        this.flags = new byte[entries];
        this.ages = new byte[entries];
    }

    /** Marks the start of a new search, so old entries can be replaced in preference. */
    public void newGeneration() {
        generation++;
    }

    public void clear() {
        java.util.Arrays.fill(keys, 0L);
        java.util.Arrays.fill(moves, null);
        java.util.Arrays.fill(depths, (byte) 0);
        generation = 0;
        hits = probes = stores = used = 0;
    }

    /**
     * Looks up a position.
     *
     * @return the entry, or {@code null} if this position is not present. The returned object
     *         is a snapshot; the table may overwrite the slot immediately afterwards.
     */
    @SuppressWarnings("unchecked")
    public <M> Entry<M> probe(long key) {
        probes++;
        int slot = (int) (key & mask);
        if (keys[slot] != key) {
            return null;
        }
        hits++;
        ages[slot] = generation;
        return new Entry<>(scores[slot], depths[slot], flags[slot], (M) moves[slot]);
    }

    /**
     * Stores a result, preferring to keep deeper and newer entries.
     *
     * <p>A pure always-replace policy loses the expensive deep entries to the cheap shallow
     * ones that vastly outnumber them; a pure depth-preferred policy fills the table with
     * stale deep entries from searches three moves ago and never recovers. Preferring depth
     * <em>within</em> a generation and always replacing across generations gets both.
     */
    public <M> void store(long key, int score, int depth, byte flag, M move, int ply) {
        int slot = (int) (key & mask);

        boolean occupied = keys[slot] != 0;
        boolean sameGeneration = ages[slot] == generation;
        if (occupied && sameGeneration && depths[slot] > depth && keys[slot] != key) {
            return;
        }
        if (!occupied) {
            used++;
        }

        stores++;
        keys[slot] = key;
        scores[slot] = adjustForStorage(score, ply);
        depths[slot] = (byte) Math.min(depth, 127);
        flags[slot] = flag;
        moves[slot] = move;
        ages[slot] = generation;
    }

    /**
     * Rewrites a mate score to be relative to the position rather than to the root.
     *
     * <p>This is the subtle part of storing mate scores. "Mate in 3" found at ply 10 is
     * stored as a score counted from ply 10, so that when the same position is reached at
     * ply 6 by a different move order the table still says "mate in 3 from here" rather than
     * "mate at ply 13", which would be a different and wrong claim. Getting this backwards
     * produces an engine that announces mate and then does not deliver it.
     */
    private int adjustForStorage(int score, int ply) {
        if (score > SearchResult.WIN_SCORE - 1000) {
            return score + ply;
        }
        if (score < -SearchResult.WIN_SCORE + 1000) {
            return score - ply;
        }
        return score;
    }

    /** The inverse of {@link #adjustForStorage}, applied when a stored score is used. */
    public static int adjustForUse(int score, int ply) {
        if (score > SearchResult.WIN_SCORE - 1000) {
            return score - ply;
        }
        if (score < -SearchResult.WIN_SCORE + 1000) {
            return score + ply;
        }
        return score;
    }

    public long hits() {
        return hits;
    }

    public long probes() {
        return probes;
    }

    public long stores() {
        return stores;
    }

    public int capacity() {
        return keys.length;
    }

    /** Fraction of slots ever written, as a rough measure of pressure. */
    public double fill() {
        return (double) used / keys.length;
    }

    public double hitRate() {
        return probes == 0 ? 0 : (double) hits / probes;
    }

    /** A snapshot of one stored position. */
    public record Entry<M>(int score, int depth, byte flag, M move) {

        /** True if this entry settles a search window of {@code [alpha, beta)} at {@code depth}. */
        public boolean sufficient(int wantedDepth, int alpha, int beta, int ply) {
            if (depth < wantedDepth) {
                return false;
            }
            int value = adjustForUse(score, ply);
            return switch (flag) {
                case EXACT -> true;
                case LOWER_BOUND -> value >= beta;
                case UPPER_BOUND -> value <= alpha;
                default -> false;
            };
        }

        public int value(int ply) {
            return adjustForUse(score, ply);
        }
    }
}
