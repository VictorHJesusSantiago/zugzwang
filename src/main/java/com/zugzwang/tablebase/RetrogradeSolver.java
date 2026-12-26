package com.zugzwang.tablebase;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;

import java.util.List;
import java.util.function.Consumer;

/**
 * Solves a whole endgame exactly, by working backwards from the positions that are already
 * decided.
 *
 * <h2>The algorithm</h2>
 *
 * <p>Every checkmate is a loss at distance zero. Anything from which a move reaches one of
 * those is a win at distance one. Anything all of whose moves lead to a win-for-the-opponent
 * at distance one is a loss at distance two. And so on, outwards, until nothing more can be
 * decided -- at which point everything still undecided is drawn, because a position that
 * cannot be forced to an end in any number of moves is by definition a position neither side
 * can win.
 *
 * <p>That last step is the part worth pausing on. Nothing proves those positions are drawn
 * directly; they are drawn because the fixed point has been reached and they were not proved
 * to be anything else. It is a genuine proof, and it is the reason the whole domain has to be
 * enumerated rather than sampled.
 *
 * <h2>Forwards edges, backwards induction</h2>
 *
 * <p>Textbook retrograde analysis walks <em>predecessors</em>: it takes a solved position and
 * asks which positions could have led to it. That is faster, and it needs every game to be
 * able to un-play a move into all its possible histories -- a substantial and error-prone
 * thing to ask of each game, on top of the rules it already implements.
 *
 * <p>So this builds the successor graph once and then iterates the same backward induction
 * over it. The result is identical and the cost is one move generation per position plus a
 * handful of cheap array passes. Building the graph up front is what makes it affordable:
 * doing it the naive way, regenerating moves on every pass, costs one move generation per
 * position <em>per iteration</em>, and a thirty-iteration endgame is then thirty times slower
 * for no reason at all.
 */
public final class RetrogradeSolver {

    private Consumer<String> log = message -> { };

    public RetrogradeSolver onProgress(Consumer<String> log) {
        this.log = log == null ? message -> { } : log;
        return this;
    }

    /**
     * Three synthetic entries the graph can point at, for children that leave the domain
     * with the game already over.
     *
     * <p>King and rook against king is closed only because of this. The rook can be captured,
     * and the position that follows -- two bare kings -- is not a king-and-rook position at
     * all, so it has no index. It is also immediately drawn by insufficient material, so its
     * value is not in doubt for a moment. Treating it as a leak would reject the domain;
     * ignoring it would leave positions with no successors at all, whose value the solver
     * would then have to invent.
     */
    private static final int TERMINAL_DRAW = 0;
    private static final int TERMINAL_WIN = 1;
    private static final int TERMINAL_LOSS = 2;
    private static final int MAX_DOMAIN_SIZE = 2_000_000;
    private static final long MAX_GRAPH_EDGES = 20_000_000L;

    public <M> Tablebase solve(TablebaseDomain<M> domain) {
        int size = domain.size();
        if (size <= 0 || size > MAX_DOMAIN_SIZE) {
            throw new IllegalArgumentException("tablebase domain size must be between 1 and "
                    + MAX_DOMAIN_SIZE + ": " + size);
        }
        int extended = size + 3;
        log.accept("solving " + domain.describe());

        byte[] values = new byte[extended];
        short[] distances = new short[extended];

        values[size + TERMINAL_DRAW] = Tablebase.DRAW;
        values[size + TERMINAL_WIN] = Tablebase.WIN;
        values[size + TERMINAL_LOSS] = Tablebase.LOSS;

        int[] offsets = new int[extended + 1];
        int[] edges;
        int legal = 0;
        int terminal = 0;
        int exits = 0;

        // --- pass one: classify every index, and count where its moves lead
        {
            int[] counts = new int[extended];
            long totalEdges = 0;

            for (int index = 0; index < size; index++) {
                Game<M> game = domain.position(index);
                if (game == null) {
                    values[index] = Tablebase.INVALID;
                    continue;
                }
                legal++;

                Outcome outcome = game.outcome();
                if (outcome.finished()) {
                    terminal++;
                    values[index] = classify(outcome, game);
                    distances[index] = 0;
                    continue;
                }

                int successors = 0;
                for (M move : game.legalMoves()) {
                    game.play(move);
                    boolean inside = domain.index(game) >= 0;
                    boolean over = !inside && game.outcome().finished();
                    game.undo();

                    if (inside) {
                        successors++;
                    } else if (over) {
                        successors++;
                        exits++;
                    } else {
                        game.play(move);
                        String escaped = game.render();
                        game.undo();
                        throw new IllegalStateException(
                                domain.name() + " is not closed: from index " + index
                                        + ", the move " + game.describe(move)
                                        + " leaves the domain and the game is still going.\n"
                                        + escaped);
                    }
                }
                counts[index] = successors;
                totalEdges += successors;
                if (totalEdges > MAX_GRAPH_EDGES) {
                    throw new IllegalArgumentException("tablebase graph exceeds the "
                            + MAX_GRAPH_EDGES + "-edge resource limit");
                }
            }

            log.accept(String.format(
                    "  %,d legal positions, %,d already over, %,d moves (%,d of them leaving "
                            + "the domain into a finished game)",
                    legal, terminal, totalEdges, exits));

            for (int index = 0; index < extended; index++) {
                offsets[index + 1] = offsets[index] + counts[index];
            }
            edges = new int[(int) totalEdges];

            // --- pass two: write the edges, now that their positions are known
            for (int index = 0; index < size; index++) {
                if (counts[index] == 0) {
                    continue;
                }
                Game<M> game = domain.position(index);
                int write = offsets[index];

                for (M move : game.legalMoves()) {
                    game.play(move);
                    int child = domain.index(game);
                    Outcome childOutcome = child >= 0 ? null : game.outcome();
                    Player childMover = game.sideToMove();
                    game.undo();

                    if (child >= 0) {
                        edges[write++] = child;
                    } else if (childOutcome != null && childOutcome.finished()) {
                        edges[write++] = size + switch (classify(childOutcome, childMover)) {
                            case Tablebase.WIN -> TERMINAL_WIN;
                            case Tablebase.LOSS -> TERMINAL_LOSS;
                            default -> TERMINAL_DRAW;
                        };
                    }
                }
            }
        }

        // --- and then backward induction, one distance at a time
        //
        // Results found during a sweep are held back and committed only when the sweep ends.
        // Updating in place instead is the natural way to write this and it is wrong: a
        // parent processed later in the same sweep reads a child that was resolved moments
        // earlier, so it is no longer comparing children that all belong to earlier
        // distances. The values it produces are still won, lost and drawn correctly -- only
        // the distances are inflated, which is exactly the sort of error that looks like it
        // works. Measured, it reported king and queen against king as a win in 43 plies where
        // the true maximum is 19.
        int[] pendingIndex = new int[size];
        byte[] pendingValue = new byte[size];
        short[] pendingDistance = new short[size];

        int iteration = 0;
        int resolved;
        do {
            resolved = 0;
            iteration++;

            for (int index = 0; index < size; index++) {
                if (values[index] != Tablebase.UNKNOWN) {
                    continue;
                }
                int from = offsets[index];
                int to = offsets[index + 1];

                int bestWin = Integer.MAX_VALUE;
                int worstLoss = -1;
                boolean allLosing = true;

                for (int edge = from; edge < to; edge++) {
                    byte childValue = values[edges[edge]];
                    int childDistance = distances[edges[edge]];

                    if (childValue == Tablebase.LOSS) {
                        // The opponent is lost there, so going there wins.
                        bestWin = Math.min(bestWin, childDistance + 1);
                    } else if (childValue == Tablebase.WIN) {
                        worstLoss = Math.max(worstLoss, childDistance + 1);
                    } else {
                        // Undecided or drawn: not forced to lose.
                        allLosing = false;
                    }
                }

                if (bestWin != Integer.MAX_VALUE) {
                    // A win is decided the moment one winning move is known, and the shortest
                    // is taken -- which is what makes the number a distance to mate rather
                    // than a distance to some mate.
                    pendingIndex[resolved] = index;
                    pendingValue[resolved] = Tablebase.WIN;
                    pendingDistance[resolved] = (short) bestWin;
                    resolved++;
                } else if (allLosing) {
                    // Every move loses, so take the longest. The losing side defends as long
                    // as it can, and a table that recorded the shortest would have the loser
                    // hurrying into mate.
                    pendingIndex[resolved] = index;
                    pendingValue[resolved] = Tablebase.LOSS;
                    pendingDistance[resolved] = (short) worstLoss;
                    resolved++;
                }
            }

            for (int i = 0; i < resolved; i++) {
                values[pendingIndex[i]] = pendingValue[i];
                distances[pendingIndex[i]] = pendingDistance[i];
            }

            if (resolved > 0) {
                log.accept(String.format("  iteration %d: %,d positions decided",
                        iteration, resolved));
            }
        } while (resolved > 0);

        // --- whatever survives the fixed point cannot be forced either way
        int drawn = 0;
        for (int index = 0; index < size; index++) {
            if (values[index] == Tablebase.UNKNOWN) {
                values[index] = Tablebase.DRAW;
                distances[index] = 0;
                drawn++;
            }
        }
        log.accept(String.format(
                "  %,d positions are drawn: nothing can be forced from them", drawn));

        Tablebase table = new Tablebase(domain.name(),
                java.util.Arrays.copyOf(values, size),
                java.util.Arrays.copyOf(distances, size));
        log.accept("  " + table.summary());
        return table;
    }

    private static <M> byte classify(Outcome outcome, Game<M> game) {
        return classify(outcome, game.sideToMove());
    }

    private static byte classify(Outcome outcome, Player toMove) {
        if (outcome.isDraw()) {
            return Tablebase.DRAW;
        }
        return outcome.winner() == toMove ? Tablebase.WIN : Tablebase.LOSS;
    }

    /**
     * The winning move in a solved position, or {@code null} if there is none.
     *
     * <p>Prefers the fastest win, and failing that the longest resistance. Both matter: an
     * engine that picks any winning move can shuffle indefinitely in a won position and draw
     * by the fifty-move rule, and one that resigns itself to any losing move throws away the
     * chance that the opponent goes wrong.
     */
    public static <M> M bestMove(Tablebase table, TablebaseDomain<M> domain, Game<M> game) {
        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return null;
        }

        M best = null;
        int bestRank = Integer.MIN_VALUE;
        int bestDistance = 0;

        Player us = game.sideToMove();

        for (M move : moves) {
            game.play(move);
            Outcome outcome = game.outcome();
            Tablebase.Entry entry = table.probe(domain, game);
            game.undo();

            int rank;
            int distance;

            if (outcome.finished()) {
                // A terminal position is its own answer and does not need the table.
                rank = outcome.isDraw() ? 1 : outcome.winner() == us ? 2 : 0;
                distance = 0;
            } else if (entry == null) {
                continue;
            } else {
                // The entry is from the opponent's point of view, one move from now.
                rank = entry.isLoss() ? 2 : entry.isDraw() ? 1 : 0;
                distance = entry.distance();
            }

            // Among equally good moves: win as fast as possible, lose as slowly as possible.
            boolean better = rank > bestRank
                    || rank == bestRank && (rank == 2 ? distance < bestDistance
                                                      : distance > bestDistance);
            if (best == null || better) {
                best = move;
                bestRank = rank;
                bestDistance = distance;
            }
        }
        return best;
    }
}
