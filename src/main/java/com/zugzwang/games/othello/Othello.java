package com.zugzwang.games.othello;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;

import java.util.ArrayList;
import java.util.List;

/**
 * Othello, or Reversi, on the standard eight by eight board.
 *
 * <p>Represented as two bitboards, one per colour. Every rule in the game -- which squares
 * are legal, which discs flip, when a player must pass -- reduces to shifting and masking
 * those two longs, and the whole move generator fits in a screen. That is not only elegant:
 * Monte Carlo search wants tens of thousands of playouts per second, and a playout is sixty
 * move generations.
 *
 * <h2>Passing, and why it is a move</h2>
 *
 * <p>A player with no legal move does not lose and the game does not end -- the turn simply
 * goes back. Only when <em>both</em> players have no move is the game over. Rather than
 * special-casing that in the search, the pass is returned as a legal move like any other, so
 * the alternation the search relies on is never broken.
 *
 * <p>It does mean the position is not fully described by the board and the side to move: two
 * identical boards differ if one of them arrived there by a pass, because that decides
 * whether a second pass ends the game. That difference is in the hash, which is what stops
 * the transposition table from answering a question about a finished game with the score of
 * an ongoing one.
 *
 * <p>Moves are the square index 0..63, with {@code -1} for a pass.
 */
public final class Othello implements Game<Integer> {

    /** The pass move. */
    public static final int PASS = -1;

    private static final long NOT_FILE_A = 0xFEFEFEFEFEFEFEFEL;
    private static final long NOT_FILE_H = 0x7F7F7F7F7F7F7F7FL;

    private static final Zobrist ZOBRIST = new Zobrist(2, 64, 1);
    private static final int PASSED_KEY = 0;

    /**
     * The classic positional weights: corners are decisive, the squares beside them are
     * poison because they hand the corner over, and edges are worth having.
     *
     * <p>Disc count is deliberately not what this measures. Being ahead on discs in the
     * middlegame is close to meaningless and often actively bad -- it usually means fewer
     * moves available, and running out of moves in Othello is how games are lost.
     */
    private static final int[] SQUARE_VALUE = {
        120, -20,  20,   5,   5,  20, -20, 120,
        -20, -40,  -5,  -5,  -5,  -5, -40, -20,
         20,  -5,  15,   3,   3,  15,  -5,  20,
          5,  -5,   3,   3,   3,   3,  -5,   5,
          5,  -5,   3,   3,   3,   3,  -5,   5,
         20,  -5,  15,   3,   3,  15,  -5,  20,
        -20, -40,  -5,  -5,  -5,  -5, -40, -20,
        120, -20,  20,   5,   5,  20, -20, 120,
    };

    private long[] discs = new long[2];
    private Player sideToMove = Player.FIRST;
    private boolean lastWasPass;
    private long hash;
    private int ply;

    private final List<long[]> history = new ArrayList<>();

    public Othello() {
        // d5 and e4 black, d4 and e5 white -- black to move, as the rules have it.
        //
        // Row 0 is rank 8, so rank 5 is row 3. Setting this up mirrored is invisible to a
        // perft count, because the starting position is symmetric under the swap: the tree
        // is exactly the same size and every published number still matches. What changes is
        // which squares the moves are called, and an opening book keyed by square would then
        // be silently transposed.
        discs[Player.FIRST.index()] = bit(3, 3) | bit(4, 4);
        discs[Player.SECOND.index()] = bit(3, 4) | bit(4, 3);
        hash = computeHash();
    }

    private static long bit(int row, int column) {
        return 1L << (row * 8 + column);
    }

    @Override
    public String name() {
        return "othello";
    }

    @Override
    public Player sideToMove() {
        return sideToMove;
    }

    @Override
    public List<Integer> legalMoves() {
        List<Integer> moves = movesFor(sideToMove);
        if (!moves.isEmpty()) {
            return moves;
        }
        // No move of its own. The game ends only if the opponent is stuck too -- and if the
        // previous player already passed, that is exactly what has been established.
        if (lastWasPass || movesFor(sideToMove.opponent()).isEmpty()) {
            return List.of();
        }
        return List.of(PASS);
    }

    private List<Integer> movesFor(Player player) {
        long own = discs[player.index()];
        long opponent = discs[player.opponent().index()];
        long empty = ~(own | opponent);

        List<Integer> moves = new ArrayList<>(16);
        long candidates = empty;
        while (candidates != 0) {
            int square = Long.numberOfTrailingZeros(candidates);
            candidates &= candidates - 1;
            if (flipsFor(square, own, opponent) != 0) {
                moves.add(square);
            }
        }
        return moves;
    }

    /**
     * The discs a move at {@code square} would turn over, as a bitboard.
     *
     * <p>Zero means the move is illegal: capturing at least one disc is what makes a move a
     * move in this game, not a side effect of it.
     */
    private static long flipsFor(int square, long own, long opponent) {
        long start = 1L << square;
        long flips = 0;

        for (int direction = 0; direction < 8; direction++) {
            long run = 0;
            long walker = shift(start, direction);

            while ((walker & opponent) != 0) {
                run |= walker;
                walker = shift(walker, direction);
            }
            // The run only flips if it is closed off by one of our own discs. A run that
            // walks into an empty square, or off the edge, flips nothing.
            if (run != 0 && (walker & own) != 0) {
                flips |= run;
            }
        }
        return flips;
    }

    /** One step in one of the eight directions, with the file masks that stop it wrapping. */
    private static long shift(long board, int direction) {
        return switch (direction) {
            case 0 -> (board << 1) & NOT_FILE_A;                    // east
            case 1 -> (board >>> 1) & NOT_FILE_H;                   // west
            case 2 -> board << 8;                                   // south
            case 3 -> board >>> 8;                                  // north
            case 4 -> (board << 9) & NOT_FILE_A;                    // south east
            case 5 -> (board << 7) & NOT_FILE_H;                    // south west
            case 6 -> (board >>> 7) & NOT_FILE_A;                   // north east
            default -> (board >>> 9) & NOT_FILE_H;                  // north west
        };
    }

    @Override
    public void play(Integer move) {
        int square = move;
        history.add(new long[] {discs[0], discs[1], lastWasPass ? 1 : 0, hash});

        if (square == PASS) {
            lastWasPass = true;
            hash ^= ZOBRIST.extra(PASSED_KEY);
        } else {
            int me = sideToMove.index();
            int them = sideToMove.opponent().index();

            long flips = flipsFor(square, discs[me], discs[them]);
            discs[me] |= flips | (1L << square);
            discs[them] &= ~flips;

            if (lastWasPass) {
                hash ^= ZOBRIST.extra(PASSED_KEY);
            }
            lastWasPass = false;

            hash ^= ZOBRIST.piece(me, square);
            long remaining = flips;
            while (remaining != 0) {
                int flipped = Long.numberOfTrailingZeros(remaining);
                remaining &= remaining - 1;
                hash ^= ZOBRIST.piece(me, flipped);
                hash ^= ZOBRIST.piece(them, flipped);
            }
        }

        sideToMove = sideToMove.opponent();
        hash ^= ZOBRIST.side();
        ply++;
    }

    @Override
    public void undo() {
        long[] saved = history.remove(history.size() - 1);
        discs[0] = saved[0];
        discs[1] = saved[1];
        lastWasPass = saved[2] != 0;
        hash = saved[3];
        sideToMove = sideToMove.opponent();
        ply--;
    }

    @Override
    public Outcome outcome() {
        if (!legalMoves().isEmpty()) {
            return Outcome.ongoing();
        }
        int first = Long.bitCount(discs[0]);
        int second = Long.bitCount(discs[1]);

        if (first == second) {
            return Outcome.draw(first + " discs each");
        }
        Player winner = first > second ? Player.FIRST : Player.SECOND;
        return Outcome.win(winner, Math.max(first, second) + "-" + Math.min(first, second));
    }

    @Override
    public long hash() {
        return hash;
    }

    @Override
    public Game<Integer> copy() {
        Othello copy = new Othello();
        copy.discs = discs.clone();
        copy.sideToMove = sideToMove;
        copy.lastWasPass = lastWasPass;
        copy.hash = hash;
        copy.ply = ply;
        return copy;
    }

    /**
     * Positional value, mobility and, once the board is nearly full, disc count.
     *
     * <p>The weighting shifts with the phase because what wins Othello changes completely
     * over the course of a game. Early on, the player with more discs is usually worse off:
     * discs are liabilities that restrict where you can play, and mobility is what matters.
     * At the very end nothing matters but the count, because the count is the result. An
     * evaluation that used disc difference throughout would play the opening backwards.
     */
    @Override
    public int evaluate() {
        int me = sideToMove.index();
        int them = sideToMove.opponent().index();

        int occupied = Long.bitCount(discs[0] | discs[1]);
        int empty = 64 - occupied;

        int myDiscs = Long.bitCount(discs[me]);
        int theirDiscs = Long.bitCount(discs[them]);

        if (empty <= 8) {
            // Close enough to the end that the count is the truth.
            return (myDiscs - theirDiscs) * 100;
        }

        int positional = 0;
        long mine = discs[me];
        while (mine != 0) {
            positional += SQUARE_VALUE[Long.numberOfTrailingZeros(mine)];
            mine &= mine - 1;
        }
        long theirs = discs[them];
        while (theirs != 0) {
            positional -= SQUARE_VALUE[Long.numberOfTrailingZeros(theirs)];
            theirs &= theirs - 1;
        }

        int myMoves = movesFor(sideToMove).size();
        int theirMoves = movesFor(sideToMove.opponent()).size();
        int mobility = 0;
        if (myMoves + theirMoves != 0) {
            mobility = 100 * (myMoves - theirMoves) / (myMoves + theirMoves);
        }

        // Frontier discs -- ones adjacent to an empty square -- are the discs the opponent
        // can attack. Fewer is better, which is the formal version of "do not grab territory
        // early".
        int frontier = frontierCount(discs[them]) - frontierCount(discs[me]);

        return positional + 8 * mobility + 4 * frontier + (myDiscs - theirDiscs);
    }

    private int frontierCount(long board) {
        long empty = ~(discs[0] | discs[1]);
        long adjacent = 0;
        for (int direction = 0; direction < 8; direction++) {
            adjacent |= shift(empty, direction);
        }
        return Long.bitCount(board & adjacent);
    }

    @Override
    public int ply() {
        return ply;
    }

    @Override
    public int remainingPlyBound() {
        // Every real move fills a square, and at most a couple of passes can intervene.
        return 64 - Long.bitCount(discs[0] | discs[1]) + 2;
    }

    @Override
    public int orderingHint(Integer move) {
        // Corners first, adjacent-to-corner last. The same knowledge the evaluation uses,
        // applied where it is cheapest: deciding what to look at first.
        return move == PASS ? 0 : SQUARE_VALUE[move];
    }

    @Override
    public String label(Player player) {
        return player == Player.FIRST ? "black" : "white";
    }

    @Override
    public String render() {
        StringBuilder text = new StringBuilder("   a b c d e f g h\n");
        for (int row = 0; row < 8; row++) {
            text.append(8 - row).append(' ');
            for (int column = 0; column < 8; column++) {
                long square = bit(row, column);
                char symbol = (discs[0] & square) != 0 ? 'X'
                        : (discs[1] & square) != 0 ? 'O' : '.';
                text.append(' ').append(symbol);
            }
            text.append(' ').append(8 - row).append('\n');
        }
        text.append("   a b c d e f g h\n");
        text.append("black ").append(Long.bitCount(discs[0]))
            .append("  white ").append(Long.bitCount(discs[1]))
            .append("  to move ").append(label(sideToMove)).append('\n');
        return text.toString();
    }

    @Override
    public String describe(Integer move) {
        if (move == PASS) {
            return "pass";
        }
        return String.valueOf((char) ('a' + move % 8)) + (8 - move / 8);
    }

    @Override
    public Integer parse(String text) {
        String trimmed = text.trim().toLowerCase();
        for (Integer move : legalMoves()) {
            if (describe(move).equals(trimmed)) {
                return move;
            }
        }
        return null;
    }

    /** Disc counts, for tests and for the arena's result table. */
    public int discCount(Player player) {
        return Long.bitCount(discs[player.index()]);
    }

    /** The raw bitboard for a colour. */
    public long board(Player player) {
        return discs[player.index()];
    }

    private long computeHash() {
        long value = 0;
        for (int player = 0; player < 2; player++) {
            long board = discs[player];
            while (board != 0) {
                int square = Long.numberOfTrailingZeros(board);
                board &= board - 1;
                value ^= ZOBRIST.piece(player, square);
            }
        }
        if (sideToMove == Player.SECOND) {
            value ^= ZOBRIST.side();
        }
        if (lastWasPass) {
            value ^= ZOBRIST.extra(PASSED_KEY);
        }
        return value;
    }
}
