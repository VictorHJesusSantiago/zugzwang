package com.zugzwang.search.minimax;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
import com.zugzwang.search.Tactical;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Negamax with alpha-beta pruning, and the standard scaffolding that makes it strong.
 *
 * <p>The core is four lines of recursion. Everything else in this class exists to make those
 * four lines visit the right nodes:
 *
 * <ul>
 *   <li><b>Iterative deepening</b> -- search to depth 1, then 2, then 3. It sounds wasteful
 *       and is the opposite: the shallow searches cost a few percent of the deep one and fill
 *       the transposition table with exactly the move-ordering information the deep one needs.
 *       It also means the search can be stopped at any moment and still have a complete
 *       answer from the last finished depth.</li>
 *   <li><b>Transposition table</b> -- most nodes at depth eight have already been seen.</li>
 *   <li><b>Killer and history heuristics</b> -- a quiet move that caused a cutoff elsewhere
 *       at the same depth is very likely to cause one here too.</li>
 *   <li><b>Principal variation search</b> -- after the first move, assume it was best and
 *       verify the rest with a null window, which is far cheaper. Re-search only if the
 *       assumption turns out to be wrong.</li>
 *   <li><b>Late move reductions</b> -- moves late in a well-ordered list are unlikely to be
 *       best, so search them shallower and only fully if they surprise us.</li>
 *   <li><b>Quiescence</b> and <b>null move pruning</b> -- for games that opt in through
 *       {@link Tactical}.</li>
 * </ul>
 *
 * <h2>The invariant that matters</h2>
 *
 * <p>Every one of those is a heuristic that changes which nodes are visited, and every one of
 * them can be wrong. Alpha-beta itself cannot: it is exact, and returns precisely what plain
 * minimax returns. That distinction is the basis of this package's tests -- alpha-beta is
 * checked against an unpruned minimax on thousands of positions, and each optional heuristic
 * is checked against alpha-beta with it turned off. A speedup that changes the answer is not
 * a speedup, it is a bug, and it will only ever show up as slightly worse play.
 */
public final class AlphaBeta<M> implements Engine<M> {

    private static final int MAX_PLY = SearchLimits.MAX_DEPTH + 64;
    private static final int HISTORY_SIZE = 1 << 14;

    private final TranspositionTable table;
    private final Options options;

    private final Object[][] pv = new Object[MAX_PLY][MAX_PLY];
    private final int[] pvLength = new int[MAX_PLY];
    private final Object[][] killers = new Object[MAX_PLY][2];
    private final int[] history = new int[HISTORY_SIZE];

    private long nodes;
    private long deadline;
    private long nodeLimit;
    private boolean aborted;
    private Consumer<SearchResult<M>> listener = result -> { };

    public AlphaBeta() {
        this(new Options());
    }

    public AlphaBeta(Options options) {
        this.options = options;
        this.table = new TranspositionTable(options.tableMegabytes);
    }

    /** Everything tunable, in one place, so a test can turn a single heuristic off. */
    public static final class Options {
        public int tableMegabytes = 16;
        public boolean transpositions = true;
        public boolean killers = true;
        public boolean historyHeuristic = true;
        public boolean principalVariationSearch = true;
        public boolean lateMoveReductions = true;
        public boolean nullMove = true;
        public boolean quiescence = true;
        public boolean aspiration = true;
        public boolean checkExtensions = true;
        public int quiescenceLimit = 32;

        /** Everything off: exactly alpha-beta, for comparing against. */
        public static Options plain() {
            Options options = new Options();
            options.transpositions = false;
            options.killers = false;
            options.historyHeuristic = false;
            options.principalVariationSearch = false;
            options.lateMoveReductions = false;
            options.nullMove = false;
            options.quiescence = false;
            options.aspiration = false;
            options.checkExtensions = false;
            return options;
        }
    }

    @Override
    public String name() {
        return "alphabeta";
    }

    public TranspositionTable table() {
        return table;
    }

    /** Called with the result of every completed iteration, for a progress display. */
    public void onIteration(Consumer<SearchResult<M>> listener) {
        this.listener = listener == null ? result -> { } : listener;
    }

    @Override
    public void reset() {
        table.clear();
        java.util.Arrays.fill(history, 0);
        for (Object[] pair : killers) {
            pair[0] = null;
            pair[1] = null;
        }
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        long started = System.nanoTime();
        this.nodes = 0;
        this.aborted = false;
        this.nodeLimit = limits.nodes();
        this.deadline = limits.millis() == Long.MAX_VALUE
                ? Long.MAX_VALUE
                : started + limits.millis() * 1_000_000L;

        table.newGeneration();
        decayHistory();
        for (Object[] pair : killers) {
            pair[0] = null;
            pair[1] = null;
        }

        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return new SearchResult<>(null, terminalScore(game.outcome(), game.sideToMove(), 0),
                    0, 0, 0, List.of(), name());
        }
        // There is deliberately no shortcut for "only one legal move". Returning it
        // unsearched saves real time in a game and reports a score of zero for a position
        // that may be a forced mate -- and the score is not a decoration: the arena reads
        // it, the opening book weighs moves by it, and a caller comparing engines on their
        // evaluations gets a flat lie. The move is forced either way, so the only thing the
        // shortcut buys is the wrong answer to a question somebody asked.

        SearchResult<M> best = null;
        int previousScore = 0;

        for (int depth = 1; depth <= limits.depth(); depth++) {
            int score = searchRoot(game, depth, previousScore);

            if (aborted) {
                break;
            }

            previousScore = score;
            best = new SearchResult<>(rootMove(), score, depth, nodes,
                    elapsed(started), extractPrincipalVariation(), name());
            listener.accept(best);

            // A proven result cannot improve, and searching deeper only wastes the clock.
            if (best.decisive() && best.distanceToEnd() <= depth) {
                break;
            }

            // Nor is there anything left when the depth has passed the longest the game can
            // still last. Without this the search happily reports depth 128 on a tic-tac-toe
            // position with four squares free, having spent a second re-proving a tree it
            // exhausted in the first millisecond.
            int remaining = game.remainingPlyBound();
            if (remaining >= 0 && depth >= remaining) {
                break;
            }
        }

        if (best == null) {
            // Not even depth one finished. Any legal move beats returning nothing.
            best = new SearchResult<>(moves.get(0), 0, 0, nodes,
                    elapsed(started), List.of(moves.get(0)), name());
        }
        return best;
    }

    @SuppressWarnings("unchecked")
    private M rootMove() {
        return (M) pv[0][0];
    }

    /**
     * One iteration, with an aspiration window around the previous score.
     *
     * <p>The window is a bet that the score will not move much between depths, which is true
     * far more often than not and makes the search cheaper when it holds. When the bet loses
     * -- the score falls outside the window -- the result is not wrong, only unusable: the
     * search proved a bound rather than a value, and has to be repeated with a wider window.
     */
    private int searchRoot(Game<M> game, int depth, int previousScore) {
        if (!options.aspiration || depth <= 3) {
            return negamax(game, depth, -SearchResult.INFINITY, SearchResult.INFINITY, 0, true);
        }

        int window = 40;
        while (true) {
            int alpha = Math.max(previousScore - window, -SearchResult.INFINITY);
            int beta = Math.min(previousScore + window, SearchResult.INFINITY);

            int score = negamax(game, depth, alpha, beta, 0, true);
            if (aborted) {
                return score;
            }
            if (score > alpha && score < beta) {
                return score;
            }
            if (window > 2000) {
                return negamax(game, depth, -SearchResult.INFINITY, SearchResult.INFINITY, 0, true);
            }
            window *= 4;
        }
    }

    // ------------------------------------------------------------------ the search itself

    private int negamax(Game<M> game, int depth, int alpha, int beta, int ply, boolean isPv) {
        if (ply < MAX_PLY) {
            pvLength[ply] = 0;
        }

        if ((++nodes & 1023) == 0 && outOfTime()) {
            aborted = true;
            return 0;
        }

        Outcome outcome = game.outcome();
        if (outcome.finished()) {
            return terminalScore(outcome, game.sideToMove(), ply);
        }

        if (ply >= MAX_PLY - 1) {
            return game.evaluate();
        }

        if (depth <= 0) {
            return options.quiescence && game instanceof Tactical
                    ? quiescence(game, alpha, beta, ply, 0)
                    : game.evaluate();
        }

        int originalAlpha = alpha;
        long key = game.hash();

        M tableMove = null;
        if (options.transpositions) {
            TranspositionTable.Entry<M> entry = table.probe(key);
            if (entry != null) {
                tableMove = entry.move();
                // Never cut off at the root: the caller needs an actual move, and a table
                // entry proves a score without providing a line to play.
                if (ply > 0 && !isPv && entry.sufficient(depth, alpha, beta, ply)) {
                    return entry.value(ply);
                }
            }
        }

        Tactical<M> tactics = game instanceof Tactical ? (Tactical<M>) game : null;
        boolean forced = tactics != null && tactics.forced();

        if (options.checkExtensions && forced) {
            depth++;
        }

        if (options.nullMove && !isPv && !forced && depth >= 3
                && tactics != null && tactics.nullMoveSafe() && beta < SearchResult.WIN_SCORE - 1000) {
            int reduction = 2 + depth / 6;
            tactics.playNull();
            int score = -negamax(game, depth - 1 - reduction, -beta, -beta + 1, ply + 1, false);
            tactics.undoNull();

            if (aborted) {
                return 0;
            }
            if (score >= beta) {
                // Not returning the null-move score itself: it is an artefact of a move that
                // does not exist. Beta is the weakest claim consistent with what was proved.
                return beta;
            }
        }

        List<M> moves = orderedMoves(game, tableMove, ply);
        int best = -SearchResult.INFINITY;
        M bestMove = null;
        int searched = 0;

        for (M move : moves) {
            boolean quiet = isQuiet(game, tactics, move);

            game.play(move);
            int score;

            if (searched == 0 || !options.principalVariationSearch) {
                score = -negamax(game, depth - 1, -beta, -alpha, ply + 1, isPv);
            } else {
                int reduction = 0;
                // Never reduced on the principal variation. Late move reductions are a bet
                // that a move ordered late is not best, and the bet is sometimes lost -- so
                // it is not made along the line the engine is actually going to play, where
                // being wrong costs the move choice rather than a little search efficiency.
                if (options.lateMoveReductions && !isPv
                        && depth >= 3 && searched >= 3 && quiet && !forced) {
                    reduction = 1 + (searched >= 6 ? 1 : 0);
                    reduction = Math.min(reduction, depth - 2);
                }

                score = -negamax(game, depth - 1 - reduction, -alpha - 1, -alpha, ply + 1, false);

                // The null window said "not better than alpha". If it says otherwise, or if a
                // reduced search came back high, the shortcut was wrong here and the move has
                // to be searched properly. Skipping this re-search is how a reduction turns
                // from a speedup into a blunder.
                if (score > alpha && (reduction > 0 || score < beta)) {
                    score = -negamax(game, depth - 1, -beta, -alpha, ply + 1, isPv);
                }
            }

            game.undo();
            searched++;

            if (aborted) {
                return 0;
            }

            if (score > best) {
                best = score;
                bestMove = move;

                if (score > alpha) {
                    alpha = score;
                    recordPrincipalVariation(ply, move);

                    if (alpha >= beta) {
                        if (quiet) {
                            rememberKiller(ply, move);
                            rememberHistory(move, depth);
                        }
                        break;
                    }
                }
            }
        }

        if (options.transpositions && !aborted) {
            byte flag = best <= originalAlpha ? TranspositionTable.UPPER_BOUND
                    : best >= beta ? TranspositionTable.LOWER_BOUND
                    : TranspositionTable.EXACT;
            table.store(key, best, depth, flag, bestMove, ply);
        }

        return best;
    }

    /**
     * Searches only the violent moves, until the position stops changing hands.
     *
     * <p>The "stand pat" score is the crux: a player is not obliged to capture, so the value
     * of the position is at least its static evaluation, and only captures that beat it are
     * worth examining. Without that floor the search would assume every capture is forced and
     * badly misvalue any position where declining is best.
     */
    private int quiescence(Game<M> game, int alpha, int beta, int ply, int depth) {
        if ((++nodes & 1023) == 0 && outOfTime()) {
            aborted = true;
            return 0;
        }

        Outcome outcome = game.outcome();
        if (outcome.finished()) {
            return terminalScore(outcome, game.sideToMove(), ply);
        }
        if (ply >= MAX_PLY - 1 || depth >= options.quiescenceLimit) {
            return game.evaluate();
        }

        Tactical<M> tactics = (Tactical<M>) game;
        boolean forced = tactics.forced();

        int standPat = game.evaluate();
        if (!forced) {
            if (standPat >= beta) {
                return standPat;
            }
            if (standPat > alpha) {
                alpha = standPat;
            }
        }

        // In check, every legal move must be considered -- refusing to move is not an option,
        // and searching only captures would miss the king walking out of it.
        List<M> moves = forced ? game.legalMoves() : tactics.noisyMoves();
        if (moves.isEmpty()) {
            return forced ? terminalScore(game.outcome(), game.sideToMove(), ply) : standPat;
        }
        moves.sort((a, b) -> game.orderingHint(b) - game.orderingHint(a));

        int best = forced ? -SearchResult.INFINITY : standPat;

        for (M move : moves) {
            game.play(move);
            int score = -quiescence(game, -beta, -alpha, ply + 1, depth + 1);
            game.undo();

            if (aborted) {
                return 0;
            }
            if (score > best) {
                best = score;
                if (score > alpha) {
                    alpha = score;
                    if (alpha >= beta) {
                        break;
                    }
                }
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ ordering

    private List<M> orderedMoves(Game<M> game, M tableMove, int ply) {
        List<M> moves = game.legalMoves();
        if (moves.size() <= 1) {
            return moves;
        }

        int count = moves.size();
        int[] scores = new int[count];
        for (int i = 0; i < count; i++) {
            scores[i] = scoreMove(game, moves.get(i), tableMove, ply);
        }

        // Insertion sort on the parallel arrays. Move lists are short and nearly sorted after
        // the table move is placed, which is the case insertion sort is best at, and it avoids
        // boxing the comparator would cost on every comparison.
        for (int i = 1; i < count; i++) {
            int score = scores[i];
            M move = moves.get(i);
            int j = i - 1;
            while (j >= 0 && scores[j] < score) {
                scores[j + 1] = scores[j];
                moves.set(j + 1, moves.get(j));
                j--;
            }
            scores[j + 1] = score;
            moves.set(j + 1, move);
        }
        return moves;
    }

    private int scoreMove(Game<M> game, M move, M tableMove, int ply) {
        if (tableMove != null && tableMove.equals(move)) {
            return 1 << 24;
        }
        int hint = game.orderingHint(move);
        if (hint > 0) {
            return (1 << 20) + hint;
        }
        if (options.killers && ply < MAX_PLY) {
            if (move.equals(killers[ply][0])) {
                return (1 << 19) + 1;
            }
            if (move.equals(killers[ply][1])) {
                return 1 << 19;
            }
        }
        if (options.historyHeuristic) {
            return Math.min(history[historySlot(move)], (1 << 18) - 1) + hint;
        }
        return hint;
    }

    /**
     * A slot for the history heuristic, derived from the move's own hash.
     *
     * <p>A chess engine indexes history by from-square and to-square. This one cannot: it
     * does not know what a move is made of. Hashing into a fixed table gives the same effect
     * generically, and the collisions it produces are harmless -- history is a hint about
     * move ordering, and two unrelated moves sharing a counter costs a little ordering
     * quality and nothing else. It cannot make the search return a wrong answer.
     */
    private int historySlot(M move) {
        int hash = move.hashCode();
        hash ^= hash >>> 16;
        return hash & (HISTORY_SIZE - 1);
    }

    private void rememberKiller(int ply, M move) {
        if (!options.killers || ply >= MAX_PLY || move.equals(killers[ply][0])) {
            return;
        }
        killers[ply][1] = killers[ply][0];
        killers[ply][0] = move;
    }

    private void rememberHistory(M move, int depth) {
        if (options.historyHeuristic) {
            history[historySlot(move)] += depth * depth;
        }
    }

    /** Halves every counter between searches, so old positions fade instead of dominating. */
    private void decayHistory() {
        for (int i = 0; i < history.length; i++) {
            history[i] /= 2;
        }
    }

    private boolean isQuiet(Game<M> game, Tactical<M> tactics, M move) {
        if (tactics == null) {
            return game.orderingHint(move) <= 0;
        }
        return game.orderingHint(move) <= 0;
    }

    // ------------------------------------------------------------------ bookkeeping

    private void recordPrincipalVariation(int ply, M move) {
        if (ply >= MAX_PLY) {
            return;
        }
        pv[ply][0] = move;
        int childLength = ply + 1 < MAX_PLY ? pvLength[ply + 1] : 0;
        System.arraycopy(pv[ply + 1], 0, pv[ply], 1, childLength);
        pvLength[ply] = childLength + 1;
    }

    @SuppressWarnings("unchecked")
    private List<M> extractPrincipalVariation() {
        List<M> line = new ArrayList<>(pvLength[0]);
        for (int i = 0; i < pvLength[0]; i++) {
            line.add((M) pv[0][i]);
        }
        return line;
    }

    /**
     * The value of a finished game, from the side to move's point of view.
     *
     * <p>Discounted by the ply so that a faster win scores higher. Without it the search is
     * indifferent between mating now and mating in twenty moves, and an engine that is
     * indifferent to that will happily shuffle forever in a completely won position -- which
     * a fifty-move rule then turns into a draw.
     */
    static int terminalScore(Outcome outcome, Player sideToMove, int ply) {
        if (outcome.isDraw()) {
            return 0;
        }
        int magnitude = SearchResult.WIN_SCORE - ply;
        return outcome.winner() == sideToMove ? magnitude : -magnitude;
    }

    private boolean outOfTime() {
        return nodes >= nodeLimit || System.nanoTime() >= deadline;
    }

    private long elapsed(long startedNanos) {
        return Math.max(1, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    public long nodes() {
        return nodes;
    }
}
