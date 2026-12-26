package com.zugzwang.search.mcts;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Monte Carlo tree search with UCT, RAVE and proof propagation.
 *
 * <p>Where alpha-beta needs someone to have written an evaluation function, this needs
 * nothing but the rules. It estimates a move's value by playing the game out at random from
 * there, thousands of times, and averaging. That sounds far too crude to work and it is the
 * reason computers can play Go at all: the game has a branching factor near 250 and no
 * evaluation function anybody has ever written is worth much, so the search that needs
 * neither wins.
 *
 * <h2>The four steps</h2>
 *
 * <ol>
 *   <li><b>Selection</b> -- walk down the tree, at each node choosing the child that maximises
 *       {@code Q + c*sqrt(ln(N)/n)}. The first term is exploitation, the second exploration,
 *       and the balance between them is the entire algorithm. A node visited rarely gets a
 *       large bonus, so nothing is dismissed on the evidence of two playouts.</li>
 *   <li><b>Expansion</b> -- add one child for a move not yet tried.</li>
 *   <li><b>Simulation</b> -- play random moves to the end.</li>
 *   <li><b>Backpropagation</b> -- add the result to every node on the path.</li>
 * </ol>
 *
 * <h2>Whose value is stored</h2>
 *
 * <p>The bug this algorithm is most often written with is a sign error in step four. Each
 * node stores the value <em>of the player who moved into it</em>, not of the player to move
 * there, because that is the player whose decision the parent is making when it compares
 * this child against its siblings. Get it backwards and the search reliably selects its
 * worst move, which is at least easy to notice; get it backwards only for draws and it plays
 * well for a hundred moves and then throws a won game away.
 *
 * @param <M> the move type
 */
public final class MonteCarloTreeSearch<M> implements Engine<M> {

    private static final long DEFAULT_TIME_BUDGET_MILLIS = 1_000;

    private final Options options;
    private final Random random;

    private Node<M> root;
    private long playouts;
    private Consumer<SearchResult<M>> listener = result -> { };

    public MonteCarloTreeSearch() {
        this(new Options());
    }

    public MonteCarloTreeSearch(Options options) {
        this.options = options;
        this.random = new Random(options.seed);
    }

    /** Everything tunable. */
    public static final class Options {

        /**
         * The exploration constant. {@code sqrt(2)} is the value UCB1's regret bound is
         * proved for, on rewards in {@code [0, 1]} -- which is exactly the scale used here.
         * Engines tuned for a specific game usually end up lower, around 0.5 to 1.0, because
         * a real game tree is not the bandit problem the bound assumes.
         */
        public double exploration = Math.sqrt(2);

        /** Expand a node only once it has been visited this often, to keep the tree small. */
        public int expansionThreshold = 1;

        /** Cap on playout length, for games that can wander indefinitely. */
        public int playoutLimit = 400;

        /** Use the all-moves-as-first heuristic to share statistics between siblings. */
        public boolean rave = true;

        /** How quickly RAVE's influence fades as real visits accumulate. */
        public double raveBias = 0.05;

        /** Propagate proven wins and losses exactly, instead of averaging them. */
        public boolean solver = true;

        /** Keep the relevant subtree when the game moves on. */
        public boolean reuseTree = true;

        public long seed = 0x9E3779B97F4A7C15L;
    }

    @Override
    public String name() {
        return options.rave ? "mcts-rave" : "mcts";
    }

    public void onIteration(Consumer<SearchResult<M>> listener) {
        this.listener = listener == null ? result -> { } : listener;
    }

    @Override
    public void reset() {
        root = null;
    }

    /**
     * Keeps the part of the tree that is still relevant after a move is played.
     *
     * <p>The subtree under the move actually chosen was built with real work and is still
     * valid; discarding it throws away most of a search every turn. The catch is that it is
     * only valid if the caller really did play that move on the same game, which is why the
     * root's hash is checked before the tree is trusted in {@link #search}.
     */
    public void advance(M move) {
        if (!options.reuseTree || root == null) {
            root = null;
            return;
        }
        root = root.childFor(move);
        if (root != null) {
            root.parent = null;
        }
    }

    @Override
    public SearchResult<M> search(Game<M> game, SearchLimits limits) {
        long started = System.nanoTime();
        playouts = 0;

        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return new SearchResult<>(null, 0, 0, 0, 1, List.of(), name());
        }
        if (moves.size() == 1) {
            return new SearchResult<>(moves.get(0), 0, 0, 1, 1, List.of(moves.get(0)), name());
        }

        if (root == null || root.hash != game.hash()) {
            root = new Node<>(null, null, game.sideToMove(), game.hash(), moves);
        }

        long budget = limits.nodes();
        long timeBudgetMillis = limits.millis();
        // A fixed tree depth is not a playout budget. Use the CLI's default when
        // neither a time budget nor a playout count was supplied.
        if (budget == Long.MAX_VALUE && timeBudgetMillis == Long.MAX_VALUE) {
            timeBudgetMillis = DEFAULT_TIME_BUDGET_MILLIS;
        }
        long timeBudgetNanos = TimeUnit.MILLISECONDS.toNanos(timeBudgetMillis);

        List<M> amaf = new ArrayList<>();

        while (playouts < budget && (timeBudgetNanos == Long.MAX_VALUE
                || System.nanoTime() - started < timeBudgetNanos)) {
            playouts++;
            amaf.clear();

            int depth = descend(game, amaf);
            undo(game, depth);

            if (root.proven) {
                break;      // the game is solved from here; more playouts cannot change it
            }
        }

        SearchResult<M> result = report(started);
        listener.accept(result);
        return result;
    }

    /**
     * One full iteration, leaving the game {@code depth} plies deep so the caller can rewind.
     *
     * <p>Returning the depth rather than undoing here is what lets the whole search run on a
     * single game object with no copying at all -- the same reason the game interface has
     * {@link Game#undo()} in the first place.
     */
    private int descend(Game<M> game, List<M> amaf) {
        Node<M> node = root;
        int depth = 0;

        // --- selection
        while (node.untried.isEmpty() && !node.children.isEmpty() && !node.proven) {
            Node<M> child = select(node);
            game.play(child.move);
            amaf.add(child.move);
            node = child;
            depth++;
        }

        // --- expansion
        if (!node.proven && !game.isTerminal()
                && !node.untried.isEmpty() && node.visits >= options.expansionThreshold) {
            M move = node.untried.remove(random.nextInt(node.untried.size()));
            game.play(move);
            amaf.add(move);
            depth++;

            node = node.addChild(move, game.sideToMove(), game.hash(), game.legalMoves());
        }

        // --- simulation
        double value;
        Outcome terminal = game.outcome();
        if (node.proven) {
            value = node.provenValue;
        } else if (terminal.finished()) {
            value = terminal.score(node.playerJustMoved);
            if (options.solver) {
                // A terminal node is not an estimate. Marking it proven lets the exact result
                // climb the tree instead of being averaged into oblivion by its siblings.
                node.prove(value);
            }
        } else {
            value = simulate(game, node.playerJustMoved, amaf);
        }

        // --- backpropagation
        backPropagate(node, value, amaf);
        return depth;
    }

    /**
     * The UCT formula, blended with RAVE where enabled.
     *
     * <p>RAVE -- rapid action value estimation -- assumes that a move which does well
     * <em>anywhere</em> in a subtree is probably good <em>here</em>. That assumption is
     * plainly false in general, and it is a good first guess when a node has been visited
     * five times and its real statistics are noise. So the weight given to it starts near one
     * and decays to zero as real visits arrive, which is the {@code beta} below.
     */
    private Node<M> select(Node<M> node) {
        double logParent = Math.log(Math.max(1, node.visits));
        Node<M> best = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        for (Node<M> child : node.children) {
            // A child's stored value is from the point of view of the player who moved
            // into it -- which is exactly the player choosing here. So it reads directly,
            // with no flip, and that is the one place this algorithm is usually written
            // wrong.
            //
            // Proven children are dropped from the selection altogether, whatever they were
            // proven to be. A proven win ends the choice; anything else has nothing left to
            // teach, and letting a proven draw compete on its accumulated average is enough
            // to trap the search: it wins the comparison against an unproven sibling, the
            // descent stops on it immediately, and the siblings that still needed proving
            // are never visited again. The search then runs forever without finishing a
            // proof it was two nodes away from.
            // A child's stored value is from the point of view of the player who moved
            // into it -- which is exactly the player choosing here. So it reads directly,
            // with no flip, and that is the one place this algorithm is usually written
            // wrong.
            //
            // A proven win ends the choice. A proven loss is dropped: it is dominated by
            // anything else on offer and a playout spent there can only re-confirm it.
            //
            // A proven draw stays in, and competes on its true value rather than on the
            // average its early playouts happened to produce. Both halves of that matter.
            // Leaving it to compete on its average traps the search -- it beats an unproven
            // sibling, the descent stops on it at once, and the siblings that still needed
            // work never get another visit. Dropping it from the selection entirely is worse
            // in a different way: a drawish game turns most of its tree into proven draws,
            // and removing all of them starves the search of the very lines it should be
            // confirming. Measured on tic-tac-toe, that version stopped converging and drifted
            // towards believing the opening position was winning.
            double exploitation;
            if (child.proven) {
                if (child.provenValue == 1.0) {
                    return child;
                }
                if (child.provenValue == 0.0) {
                    continue;
                }
                exploitation = 0.5;
            } else {
                exploitation = child.value / Math.max(1, child.visits);
            }

            if (options.rave && !child.proven && child.raveVisits > 0) {
                double raveValue = child.raveValue / child.raveVisits;
                double beta = child.raveVisits
                        / (child.raveVisits + child.visits
                           + 4.0 * options.raveBias * options.raveBias
                             * child.raveVisits * child.visits);
                exploitation = beta * raveValue + (1 - beta) * exploitation;
            }

            double exploration = options.exploration
                    * Math.sqrt(logParent / Math.max(1, child.visits));
            double score = exploitation + exploration;

            if (score > bestScore) {
                bestScore = score;
                best = child;
            }
        }

        // Every child is proven, so this node is about to be proven too, on the way back
        // up. Until then a descent still has to end somewhere.
        return best != null ? best : node.children.get(0);
    }

    /** A uniformly random playout, returning the result for {@code forPlayer}. */
    private double simulate(Game<M> game, Player forPlayer, List<M> amaf) {
        int played = 0;
        int bound = game.remainingPlyBound();
        int limit = bound >= 0 ? Math.min(bound + 1, options.playoutLimit) : options.playoutLimit;

        while (!game.isTerminal() && played < limit) {
            M move = game.randomMove(random);
            if (move == null) {
                break;
            }
            game.play(move);
            amaf.add(move);
            played++;
        }

        Outcome outcome = game.outcome();
        double value = outcome.finished()
                ? outcome.score(forPlayer)
                // The playout ran out of room. A heuristic verdict beats discarding the work,
                // and beats calling it a draw, which would quietly reward stalling.
                : squash(game.evaluate() * (game.sideToMove() == forPlayer ? 1 : -1));

        for (int i = 0; i < played; i++) {
            game.undo();
        }
        return value;
    }

    /** Maps a centipawn-ish evaluation onto the {@code [0, 1]} scale playouts live on. */
    private static double squash(int evaluation) {
        return 1.0 / (1.0 + Math.exp(-evaluation / 200.0));
    }

    private void backPropagate(Node<M> node, double value, List<M> amaf) {
        Node<M> current = node;
        double score = value;

        while (current != null) {
            current.visits++;
            current.value += score;

            if (options.rave) {
                updateRave(current, amaf, score);
            }
            if (options.solver && !current.proven) {
                current.tryToProve();
            }

            score = 1.0 - score;    // the parent's player wanted the opposite result
            current = current.parent;
        }
    }

    /**
     * Credits every move played anywhere in this iteration to the sibling that plays it here.
     *
     * <p>Only moves by the right player count. Crediting the opponent's moves as well is a
     * common and subtle mistake: it makes a move look good because the <em>opponent</em>
     * played it in a game this side happened to win.
     */
    private void updateRave(Node<M> node, List<M> amaf, double valueForThisNode) {
        if (node.children.isEmpty()) {
            return;
        }
        // Two details, both easy to get wrong and neither of which announces itself. The
        // children's point of view is the opposite of this node's; and the moves made by the
        // player choosing here are every other entry, starting at this node's own depth.
        double valueForChildren = 1.0 - valueForThisNode;

        for (int i = node.depth; i < amaf.size(); i += 2) {
            Node<M> child = node.childFor(amaf.get(i));
            if (child != null) {
                child.raveVisits++;
                child.raveValue += valueForChildren;
            }
        }
    }

    private void undo(Game<M> game, int depth) {
        for (int i = 0; i < depth; i++) {
            game.undo();
        }
    }

    private SearchResult<M> report(long startedNanos) {
        Node<M> best = chooseBest(root);

        if (best == null) {
            return new SearchResult<>(root.untried.isEmpty() ? null : root.untried.get(0),
                    0, 0, playouts, elapsed(startedNanos), List.of(), name());
        }

        List<M> line = new ArrayList<>();
        Node<M> node = best;
        int depth = 0;
        while (node != null && depth < 64) {
            line.add(node.move);
            node = node.children.isEmpty() ? null : chooseBest(node);
            depth++;
        }

        int score;
        if (best.proven) {
            score = best.provenValue == 1.0 ? SearchResult.WIN_SCORE - line.size()
                    : best.provenValue == 0.0 ? -(SearchResult.WIN_SCORE - line.size())
                    : 0;
        } else {
            // Reported on the same centipawn-ish scale as alpha-beta, so that the two
            // engines' output can be read side by side.
            double winRate = best.value / Math.max(1, best.visits);
            score = (int) Math.round(-200.0 * Math.log(1.0 / Math.max(1e-6, winRate) - 1.0 + 1e-9));
            score = Math.max(-SearchResult.WIN_SCORE + 1000,
                    Math.min(SearchResult.WIN_SCORE - 1000, score));
        }

        return new SearchResult<>(best.move, score, depth, playouts,
                elapsed(startedNanos), line, name());
    }

    /**
     * Picks the move to play, which is not the same question the selection formula answers.
     *
     * <p>Among unproven children the choice is by visit count, not by average value. The
     * most-visited child is the one the search spent its budget confirming; the
     * highest-average one is frequently a node visited three times that got lucky, and
     * picking it throws away the point of having run ten thousand playouts.
     *
     * <p>Proven children cannot be compared that way at all -- they stop being visited the
     * moment they are proven, so a proven draw always loses a visit count to a sibling the
     * search is still working on, however badly that sibling is doing. So proofs are ranked
     * first and separately: take a proven win if there is one; otherwise prefer a proven
     * draw to an unproven move that is empirically losing, and prefer the unproven move
     * otherwise, since it may yet turn out to be a win.
     */
    private Node<M> chooseBest(Node<M> node) {
        Node<M> provenDraw = null;
        Node<M> bestUnproven = null;
        Node<M> fallback = null;

        for (Node<M> child : node.children) {
            if (child.proven) {
                if (child.provenValue == 1.0) {
                    return child;
                }
                if (child.provenValue == 0.5 && provenDraw == null) {
                    provenDraw = child;
                }
                if (fallback == null || child.provenValue > fallback.provenValue) {
                    fallback = child;
                }
            } else if (bestUnproven == null || child.visits > bestUnproven.visits) {
                bestUnproven = child;
            }
        }

        if (bestUnproven == null) {
            return fallback;
        }
        if (provenDraw != null && bestUnproven.winRate() < 0.5) {
            return provenDraw;
        }
        return bestUnproven;
    }

    private long elapsed(long startedNanos) {
        return Math.max(1, (System.nanoTime() - startedNanos) / 1_000_000);
    }

    /** The root of the current tree, for inspection and tests. */
    public Node<M> root() {
        return root;
    }

    public long playouts() {
        return playouts;
    }

    /**
     * One position in the search tree.
     *
     * <p>Package-visible fields rather than accessors: this is the hottest data structure in
     * the engine and it is touched millions of times per search.
     */
    public static final class Node<M> {

        Node<M> parent;
        final M move;
        /** The player who moved into this node -- the one whose value {@link #value} holds. */
        final Player playerJustMoved;
        final long hash;
        /** Plies from the root, which is where this node's moves sit in the AMAF list. */
        final int depth;

        final List<Node<M>> children = new ArrayList<>();
        final List<M> untried;

        int visits;
        double value;
        int raveVisits;
        double raveValue;

        boolean proven;
        double provenValue;

        Node(Node<M> parent, M move, Player sideToMove, long hash, List<M> moves) {
            this.parent = parent;
            this.move = move;
            this.playerJustMoved = sideToMove.opponent();
            this.hash = hash;
            this.depth = parent == null ? 0 : parent.depth + 1;
            this.untried = new ArrayList<>(moves);
        }

        Node<M> addChild(M move, Player sideToMove, long hash, List<M> moves) {
            Node<M> child = new Node<>(this, move, sideToMove, hash, moves);
            children.add(child);
            return child;
        }

        Node<M> childFor(M move) {
            for (Node<M> child : children) {
                if (child.move.equals(move)) {
                    return child;
                }
            }
            return null;
        }

        void prove(double value) {
            proven = true;
            provenValue = value;
        }

        /**
         * Turns children's proofs into a proof of this node, exactly as minimax would.
         *
         * <p>If any child is a proven win for the player to move here, this node is a win. If
         * every child is a proven loss, this node is a loss. Anything else is not yet proved.
         * This is the whole of the MCTS-solver extension, and it is what makes the search able
         * to say "this is won" rather than "this wins 99.4% of random playouts".
         */
        void tryToProve() {
            if (children.isEmpty()) {
                return;
            }

            // One proven win settles it on its own. Requiring every child to be proven first
            // is the obvious way to write this and it deadlocks the whole search: the parent
            // has a winning move, the selection formula returns that proven child on every
            // single iteration, the descent stops there and expands nothing -- so the
            // remaining children are never explored, the node is never proven, and the
            // budget drains into re-confirming a result that was already certain. Measured,
            // that was four million playouts spent growing a fifty-node tree.
            for (Node<M> child : children) {
                if (child.proven && child.provenValue == 1.0) {
                    prove(0.0);
                    return;
                }
            }

            if (!untried.isEmpty()) {
                return;
            }

            // Otherwise every child has to be known. Each child's value is already from the
            // point of view of the player choosing here, so this is a plain maximisation --
            // complemented once at the end, because this node's own value belongs to the
            // player who moved into it.
            double bestForChooser = 0.0;
            for (Node<M> child : children) {
                if (!child.proven) {
                    return;
                }
                bestForChooser = Math.max(bestForChooser, child.provenValue);
            }
            prove(1.0 - bestForChooser);
        }

        public M move() {
            return move;
        }

        /** The position hash this node stands for, used to validate a reused tree. */
        public long hash() {
            return hash;
        }

        public int visits() {
            return visits;
        }

        /** The win rate for the player who moved into this node -- the parent's chooser. */
        public double winRate() {
            return visits == 0 ? 0.5 : value / visits;
        }

        public boolean isProven() {
            return proven;
        }

        public List<Node<M>> children() {
            return children;
        }
    }
}
