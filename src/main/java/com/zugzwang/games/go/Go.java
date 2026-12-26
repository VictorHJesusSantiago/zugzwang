package com.zugzwang.games.go;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Go, on a board of any size, with area scoring, positional superko and komi.
 *
 * <p>The rules are famously short and famously hard to implement, because two of them are
 * defined in terms of the position that <em>would</em> result from a move rather than the one
 * in front of you:
 *
 * <ul>
 *   <li><b>Capture before suicide.</b> A stone with no liberties is normally illegal to play
 *       -- unless playing it removes an enemy group first, and the resulting group does have
 *       liberties. The order matters and it is the whole of the rule.</li>
 *   <li><b>Superko.</b> A move may not recreate any position that has occurred before. The
 *       simple ko rule -- no immediate recapture of a single stone -- covers the common case
 *       and leaves longer cycles open, and a longer cycle is not a curiosity here: it makes a
 *       Monte Carlo playout run forever, which is the one thing this engine cannot survive.
 *       So the full positional rule is implemented, keyed on the same Zobrist hash the
 *       transposition table uses.</li>
 * </ul>
 *
 * <p>Scoring is area scoring, as in the Chinese and Tromp-Taylor rules: a player's score is
 * their stones on the board plus the empty points that only they can reach. Territory scoring
 * would need dead stones to be agreed first, which is a negotiation between humans and not
 * something a program can do unilaterally at the end of a random playout.
 *
 * <p>Komi is 6.5 by default -- a half point, so that the game cannot be drawn, which matters
 * more here than it looks: a search that can draw needs a three-valued result everywhere, and
 * half of Go's literature assumes it cannot happen.
 */
public final class Go implements Game<Integer> {

    /** The pass move. */
    public static final int PASS = -1;

    private static final int EMPTY = 0;
    private static final int BLACK = 1;
    private static final int WHITE = 2;

    private final int size;
    private final int points;
    private final double komi;
    private final Zobrist zobrist;

    private int[] board;
    private Player sideToMove = Player.FIRST;
    private int consecutivePasses;
    private long hash;
    private int ply;

    /** Every position that has occurred, for the superko rule. */
    private final Set<Long> seen = new HashSet<>();
    private final Deque<Undo> history = new ArrayDeque<>();

    private record Undo(int[] board, long hash, int consecutivePasses, boolean wasPass) {
    }

    private final int[] floodStack;
    private final boolean[] visited;

    public Go() {
        this(9, 6.5);
    }

    public Go(int size) {
        this(size, 6.5);
    }

    public Go(int size, double komi) {
        if (size < 2 || size > 25) {
            throw new IllegalArgumentException("board size " + size + " is not a Go board");
        }
        if (!Double.isFinite(komi)) {
            throw new IllegalArgumentException("komi must be a finite number");
        }
        this.size = size;
        this.points = size * size;
        this.komi = komi;
        this.zobrist = new Zobrist(3, points, 1);
        this.board = new int[points];
        this.floodStack = new int[points];
        this.visited = new boolean[points];
        this.hash = 0;
        seen.add(positionKey());
    }

    // ------------------------------------------------------------------ geometry

    private int neighbours(int point, int[] out) {
        int row = point / size;
        int column = point % size;
        int count = 0;

        if (row > 0) {
            out[count++] = point - size;
        }
        if (row < size - 1) {
            out[count++] = point + size;
        }
        if (column > 0) {
            out[count++] = point - 1;
        }
        if (column < size - 1) {
            out[count++] = point + 1;
        }
        return count;
    }

    private int stoneFor(Player player) {
        return player == Player.FIRST ? BLACK : WHITE;
    }

    // ------------------------------------------------------------------ the interface

    @Override
    public String name() {
        return "go";
    }

    @Override
    public Player sideToMove() {
        return sideToMove;
    }

    @Override
    public List<Integer> legalMoves() {
        if (consecutivePasses >= 2) {
            return List.of();
        }
        List<Integer> moves = new ArrayList<>(points + 1);
        for (int point = 0; point < points; point++) {
            if (board[point] == EMPTY && isLegal(point)) {
                moves.add(point);
            }
        }
        // Passing is always available, and it is the only thing left once the board is full.
        moves.add(PASS);
        return moves;
    }

    /**
     * Whether a stone may be played here.
     *
     * <p>The move is actually made on a scratch copy, because both rules that could forbid it
     * are about the position afterwards. Deciding legality by inspecting the current board --
     * counting liberties before the captures are removed -- is the standard mistake, and it
     * forbids exactly the moves that make Go interesting: the ones that fill your own last
     * liberty in order to take the opponent's group off first.
     */
    private boolean isLegal(int point) {
        int stone = stoneFor(sideToMove);
        int[] scratch = board.clone();
        scratch[point] = stone;

        int opponent = stone == BLACK ? WHITE : BLACK;
        int[] around = new int[4];
        int count = neighbours(point, around);
        boolean captured = false;

        for (int i = 0; i < count; i++) {
            int neighbour = around[i];
            if (scratch[neighbour] == opponent && !hasLiberty(scratch, neighbour)) {
                removeGroup(scratch, neighbour, null);
                captured = true;
            }
        }

        if (!captured && !hasLiberty(scratch, point)) {
            return false;       // suicide, with nothing taken to justify it
        }

        return !seen.contains(positionKey(scratch, sideToMove.opponent()));
    }

    /** Flood fill from a stone, asking only whether the group touches an empty point. */
    private boolean hasLiberty(int[] state, int start) {
        int colour = state[start];
        java.util.Arrays.fill(visited, false);

        // A local buffer, not the shared field. Every flood fill here is called from inside
        // a loop that is itself walking a neighbour list, and sharing one array between the
        // two means the inner call rewrites the list the outer loop is still reading -- so a
        // group two squares away gets captured instead of the one that actually died.
        int[] around = new int[4];
        int top = 0;
        floodStack[top++] = start;
        visited[start] = true;

        while (top > 0) {
            int point = floodStack[--top];
            int count = neighbours(point, around);
            for (int i = 0; i < count; i++) {
                int neighbour = around[i];
                if (state[neighbour] == EMPTY) {
                    return true;
                }
                if (state[neighbour] == colour && !visited[neighbour]) {
                    visited[neighbour] = true;
                    floodStack[top++] = neighbour;
                }
            }
        }
        return false;
    }

    /** Lifts a whole group, optionally recording which points were emptied. */
    private int removeGroup(int[] state, int start, List<Integer> removed) {
        int colour = state[start];
        int taken = 0;

        int[] around = new int[4];
        int top = 0;
        floodStack[top++] = start;
        state[start] = EMPTY;

        while (top > 0) {
            int point = floodStack[--top];
            taken++;
            if (removed != null) {
                removed.add(point);
            }
            int count = neighbours(point, around);
            for (int i = 0; i < count; i++) {
                int neighbour = around[i];
                if (state[neighbour] == colour) {
                    state[neighbour] = EMPTY;
                    floodStack[top++] = neighbour;
                }
            }
        }
        return taken;
    }

    @Override
    public void play(Integer move) {
        history.push(new Undo(board.clone(), hash, consecutivePasses, move == PASS));

        if (move == PASS) {
            consecutivePasses++;
        } else {
            consecutivePasses = 0;
            int stone = stoneFor(sideToMove);
            int opponent = stone == BLACK ? WHITE : BLACK;

            board[move] = stone;
            hash ^= zobrist.piece(stone, move);

            int[] around = new int[4];
            int count = neighbours(move, around);

            for (int i = 0; i < count; i++) {
                int neighbour = around[i];
                if (board[neighbour] == opponent && !hasLiberty(board, neighbour)) {
                    List<Integer> removed = new ArrayList<>();
                    removeGroup(board, neighbour, removed);
                    for (int point : removed) {
                        hash ^= zobrist.piece(opponent, point);
                    }
                }
            }
        }

        sideToMove = sideToMove.opponent();
        ply++;

        // Only placements are recorded. Superko restricts plays, not passes -- passing must
        // always be available, and a pass leaves the stones exactly where they were, so the
        // position it produces will often coincide with one already recorded. Recording it
        // anyway would put a duplicate into a set that undo then removes once, leaving the
        // history quietly wrong for every move after it.
        if (move != PASS) {
            seen.add(positionKey());
        }
    }

    @Override
    public void undo() {
        if (!history.peek().wasPass()) {
            seen.remove(positionKey());
        }

        Undo undo = history.pop();
        board = undo.board();
        hash = undo.hash();
        consecutivePasses = undo.consecutivePasses();
        sideToMove = sideToMove.opponent();
        ply--;
    }

    /**
     * The key the superko rule is keyed on: the stones plus whose turn it is.
     *
     * <p>Including the side to move is the Tromp-Taylor formulation and it is the one that
     * matches how people actually play: the same arrangement of stones with the other player
     * to move is a different situation, not a repetition.
     */
    private long positionKey() {
        return positionKey(board, sideToMove);
    }

    private long positionKey(int[] state, Player toMove) {
        long value = 0;
        for (int point = 0; point < state.length; point++) {
            if (state[point] != EMPTY) {
                value ^= zobrist.piece(state[point], point);
            }
        }
        if (toMove == Player.SECOND) {
            value ^= zobrist.side();
        }
        return value;
    }

    @Override
    public Outcome outcome() {
        if (consecutivePasses < 2) {
            return Outcome.ongoing();
        }
        double[] score = score();
        double margin = score[0] - score[1];

        if (margin > 0) {
            return Outcome.win(Player.FIRST, String.format("B+%.1f", margin));
        }
        if (margin < 0) {
            return Outcome.win(Player.SECOND, String.format("W+%.1f", -margin));
        }
        return Outcome.draw("jigo");
    }

    /**
     * Area score: stones on the board plus empty points only one colour can reach.
     *
     * <p>An empty region bordered by both colours belongs to nobody. That is the whole of the
     * counting rule, and it is the reason area scoring can be done by a program at all --
     * there is no judgement in it, and no need to agree which stones are dead first.
     *
     * @return black's score and white's, white's including komi
     */
    public double[] score() {
        boolean[] counted = new boolean[points];
        int black = 0;
        int white = 0;

        for (int point = 0; point < points; point++) {
            if (board[point] == BLACK) {
                black++;
            } else if (board[point] == WHITE) {
                white++;
            }
        }

        for (int start = 0; start < points; start++) {
            if (board[start] != EMPTY || counted[start]) {
                continue;
            }

            List<Integer> region = new ArrayList<>();
            boolean touchesBlack = false;
            boolean touchesWhite = false;

            int[] around = new int[4];
            int top = 0;
            floodStack[top++] = start;
            counted[start] = true;

            while (top > 0) {
                int point = floodStack[--top];
                region.add(point);

                int count = neighbours(point, around);
                for (int i = 0; i < count; i++) {
                    int neighbour = around[i];
                    if (board[neighbour] == BLACK) {
                        touchesBlack = true;
                    } else if (board[neighbour] == WHITE) {
                        touchesWhite = true;
                    } else if (!counted[neighbour]) {
                        counted[neighbour] = true;
                        floodStack[top++] = neighbour;
                    }
                }
            }

            if (touchesBlack && !touchesWhite) {
                black += region.size();
            } else if (touchesWhite && !touchesBlack) {
                white += region.size();
            }
        }

        return new double[] {black, white + komi};
    }

    @Override
    public long hash() {
        // The superko rule makes the history part of the position, but only for legality --
        // two identical boards have the same value however they were reached, which is what
        // a transposition table needs. So the hash stays a hash of the stones.
        return hash ^ (sideToMove == Player.SECOND ? zobrist.side() : 0);
    }

    @Override
    public Game<Integer> copy() {
        Go copy = new Go(size, komi);
        copy.board = board.clone();
        copy.sideToMove = sideToMove;
        copy.consecutivePasses = consecutivePasses;
        copy.hash = hash;
        copy.ply = ply;
        copy.seen.clear();
        copy.seen.addAll(seen);
        return copy;
    }

    /**
     * The area score as it stands, which is a poor evaluation and an honest one.
     *
     * <p>Go is the game where static evaluation famously does not work. Whether a group is
     * alive can depend on a sequence twenty moves long, and no function of the current stones
     * can see it. This exists so the generic search interface is satisfied and so a truncated
     * Monte Carlo playout has something to report; the search that plays this game well is
     * the one that does not consult it.
     */
    @Override
    public int evaluate() {
        double[] score = score();
        double margin = score[0] - score[1];
        int fromBlack = (int) Math.round(margin * 20);
        return sideToMove == Player.FIRST ? fromBlack : -fromBlack;
    }

    @Override
    public int ply() {
        return ply;
    }

    /**
     * A random move that will not fill in its own last eye.
     *
     * <p>Uniformly random Go is not merely weak, it barely terminates: a random player fills
     * in the two eyes that keep its own groups alive, the groups die, the board reopens, and
     * the game wanders for hundreds of moves. Refusing to play into a point surrounded
     * entirely by one's own stones is the one piece of knowledge every Monte Carlo Go program
     * has had since the beginning, and it is what makes playouts both finite and meaningful.
     */
    @Override
    public Integer randomMove(Random random) {
        if (consecutivePasses >= 2) {
            return null;
        }
        int start = random.nextInt(points);

        for (int offset = 0; offset < points; offset++) {
            int point = (start + offset) % points;
            if (board[point] != EMPTY || isEye(point, sideToMove)) {
                continue;
            }
            if (isLegal(point)) {
                return point;
            }
        }
        return PASS;
    }

    /** A point surrounded by one colour, with at most one diagonal held by the other. */
    private boolean isEye(int point, Player player) {
        int stone = stoneFor(player);
        int[] around = new int[4];
        int count = neighbours(point, around);
        for (int i = 0; i < count; i++) {
            if (board[around[i]] != stone) {
                return false;
            }
        }

        int row = point / size;
        int column = point % size;
        int hostile = 0;
        int diagonals = 0;

        for (int deltaRow = -1; deltaRow <= 1; deltaRow += 2) {
            for (int deltaColumn = -1; deltaColumn <= 1; deltaColumn += 2) {
                int otherRow = row + deltaRow;
                int otherColumn = column + deltaColumn;
                if (otherRow < 0 || otherRow >= size || otherColumn < 0 || otherColumn >= size) {
                    continue;
                }
                diagonals++;
                if (board[otherRow * size + otherColumn] != EMPTY
                        && board[otherRow * size + otherColumn] != stone) {
                    hostile++;
                }
            }
        }

        // On the edge every diagonal counts; in the middle one may be conceded.
        return diagonals < 4 ? hostile == 0 : hostile <= 1;
    }

    @Override
    public String label(Player player) {
        return player == Player.FIRST ? "black" : "white";
    }

    @Override
    public String render() {
        StringBuilder text = new StringBuilder("   ");
        for (int column = 0; column < size; column++) {
            text.append(' ').append(columnLetter(column));
        }
        text.append('\n');

        for (int row = 0; row < size; row++) {
            int label = size - row;
            text.append(String.format("%2d ", label));
            for (int column = 0; column < size; column++) {
                int stone = board[row * size + column];
                text.append(' ').append(stone == BLACK ? 'X' : stone == WHITE ? 'O' : '.');
            }
            text.append(String.format(" %2d%n", label));
        }

        text.append("   ");
        for (int column = 0; column < size; column++) {
            text.append(' ').append(columnLetter(column));
        }
        text.append('\n');

        double[] score = score();
        text.append(String.format("black %.0f  white %.1f (komi %.1f)  to move %s%n",
                score[0], score[1], komi, label(sideToMove)));
        return text.toString();
    }

    /** Go skips the letter I, because it looks like a one. */
    private static char columnLetter(int column) {
        char letter = (char) ('A' + column);
        return letter >= 'I' ? (char) (letter + 1) : letter;
    }

    @Override
    public String describe(Integer move) {
        if (move == PASS) {
            return "pass";
        }
        return "" + columnLetter(move % size) + (size - move / size);
    }

    @Override
    public Integer parse(String text) {
        String trimmed = text.trim().toUpperCase();
        for (Integer move : legalMoves()) {
            if (describe(move).equalsIgnoreCase(trimmed)) {
                return move;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ accessors

    public int size() {
        return size;
    }

    public double komi() {
        return komi;
    }

    /** {@code '.'}, {@code 'X'} for black or {@code 'O'} for white. */
    public char stoneAt(int point) {
        return board[point] == BLACK ? 'X' : board[point] == WHITE ? 'O' : '.';
    }

    public int pointOf(int row, int column) {
        return row * size + column;
    }

    /** How many stones are on the board, of either colour. */
    public int stoneCount() {
        int count = 0;
        for (int stone : board) {
            if (stone != EMPTY) {
                count++;
            }
        }
        return count;
    }

    public int passesInARow() {
        return consecutivePasses;
    }

    /** Places stones directly, for tests: a row per string, {@code X}, {@code O} or {@code .}. */
    public void setUp(String... rows) {
        if (rows.length != size) {
            throw new IllegalArgumentException("expected " + size + " rows, got " + rows.length);
        }
        board = new int[points];
        for (int row = 0; row < size; row++) {
            String line = rows[row].replace(" ", "");
            for (int column = 0; column < size; column++) {
                char symbol = line.charAt(column);
                board[row * size + column] = symbol == 'X' ? BLACK : symbol == 'O' ? WHITE : EMPTY;
            }
        }
        hash = 0;
        for (int point = 0; point < points; point++) {
            if (board[point] != EMPTY) {
                hash ^= zobrist.piece(board[point], point);
            }
        }
        history.clear();
        seen.clear();
        consecutivePasses = 0;
        ply = 0;
        seen.add(positionKey());
    }

    public void setSideToMove(Player player) {
        seen.remove(positionKey());
        sideToMove = player;
        seen.clear();
        seen.add(positionKey());
    }
}
