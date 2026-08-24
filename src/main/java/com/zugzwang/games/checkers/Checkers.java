package com.zugzwang.games.checkers;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * English draughts, also called American checkers, on the standard eight by eight board.
 *
 * <p>Three rules make this game more than a simplified chess, and all three are places an
 * implementation goes wrong quietly:
 *
 * <ul>
 *   <li><b>Capturing is compulsory.</b> If any jump is available, every quiet move is
 *       illegal. Generate the quiet moves anyway and the engine plays a legal-looking game
 *       that is not draughts.</li>
 *   <li><b>A jump sequence is one move.</b> The opponent does not reply between the jumps,
 *       and a sequence that can continue must continue. A search that treats each jump as a
 *       ply gets the side to move wrong halfway through a combination.</li>
 *   <li><b>Crowning ends the move.</b> A man that reaches the far rank becomes a king and
 *       stops there, even with further jumps available -- it does not get to continue as a
 *       king. This is the English rule specifically, and it is the opposite of international
 *       draughts.</li>
 * </ul>
 *
 * <p>Squares use the standard 1..32 numbering over the dark squares, the same numbering the
 * game's own literature and notation use, so {@code 11-15} means what a draughts player
 * expects it to mean.
 */
public final class Checkers implements Game<CheckersMove> {

    private static final byte EMPTY = 0;
    private static final byte BLACK_MAN = 1;
    private static final byte BLACK_KING = 2;
    private static final byte WHITE_MAN = 3;
    private static final byte WHITE_KING = 4;

    /** Plies without a capture or a man move before the game is declared drawn. */
    private static final int REVERSIBLE_LIMIT = 80;

    private static final Zobrist ZOBRIST = new Zobrist(5, 64, 0);

    /** Indexed by {@code row * 8 + column}; only the dark squares are ever occupied. */
    private byte[] board = new byte[64];

    private Player sideToMove = Player.FIRST;
    private long hash;
    private int ply;
    private int reversible;

    private final Deque<Undo> history = new ArrayDeque<>();
    private final List<Long> positions = new ArrayList<>();

    private record Undo(CheckersMove move, byte[] capturedPieces, byte movedPiece,
                        int reversible, long hash) {
    }

    public Checkers() {
        for (int square = 1; square <= 12; square++) {
            board[indexOf(square)] = BLACK_MAN;
        }
        for (int square = 21; square <= 32; square++) {
            board[indexOf(square)] = WHITE_MAN;
        }
        hash = computeHash();
        positions.add(hash);
    }

    // ------------------------------------------------------------------ square numbering

    /**
     * The board index of a numbered square.
     *
     * <p>Dark squares are those where {@code (row + column)} is odd. Numbering runs left to
     * right along each row from the top, four squares per row, which is the convention every
     * published draughts game uses.
     */
    static int indexOf(int square) {
        int zero = square - 1;
        int row = zero / 4;
        int column = 2 * (zero % 4) + ((row + 1) % 2);
        return row * 8 + column;
    }

    static int squareOf(int index) {
        int row = index / 8;
        int column = index % 8;
        return row * 4 + column / 2 + 1;
    }

    private static boolean onBoard(int row, int column) {
        return row >= 0 && row < 8 && column >= 0 && column < 8;
    }

    // ------------------------------------------------------------------ the rules

    @Override
    public String name() {
        return "checkers";
    }

    @Override
    public Player sideToMove() {
        return sideToMove;
    }

    @Override
    public List<CheckersMove> legalMoves() {
        if (drawnByRepetitionOrInactivity()) {
            return List.of();
        }

        List<CheckersMove> jumps = new ArrayList<>();
        List<CheckersMove> steps = new ArrayList<>();

        for (int index = 0; index < 64; index++) {
            byte piece = board[index];
            if (piece == EMPTY || ownerOf(piece) != sideToMove) {
                continue;
            }
            collectJumps(index, piece, index, new ArrayList<>(), new ArrayList<>(), jumps);
            if (jumps.isEmpty()) {
                collectSteps(index, piece, steps);
            }
        }

        // Compulsory capture. Not a preference or an ordering hint -- if a jump exists, the
        // quiet moves are not legal moves and must not be offered.
        return jumps.isEmpty() ? steps : jumps;
    }

    /**
     * Walks every jump sequence from {@code index}, depth first.
     *
     * <p>Captured pieces are lifted from the board as the recursion descends and put back as
     * it returns, because a piece may not be jumped twice in one sequence, and because the
     * square a piece has just left is empty and can be landed on again.
     */
    private void collectJumps(int origin, byte piece, int index, List<Integer> path,
                              List<Integer> captured, List<CheckersMove> out) {
        int row = index / 8;
        int column = index % 8;
        for (int[] direction : directionsFor(piece)) {
            int overRow = row + direction[0];
            int overColumn = column + direction[1];
            int landRow = row + 2 * direction[0];
            int landColumn = column + 2 * direction[1];

            if (!onBoard(landRow, landColumn)) {
                continue;
            }
            int over = overRow * 8 + overColumn;
            int land = landRow * 8 + landColumn;

            byte victim = board[over];
            if (victim == EMPTY || ownerOf(victim) == sideToMove) {
                continue;
            }
            if (board[land] != EMPTY && land != origin) {
                continue;
            }

            board[over] = EMPTY;
            path.add(index);
            captured.add(over);

            // Crowning ends the move, so a man that lands on the far rank stops there even
            // with another jump available. Continuing as a king here is the international
            // rule, not this one, and getting it wrong changes who wins whole endgames.
            boolean crowns = piece == BLACK_MAN && landRow == 7 || piece == WHITE_MAN && landRow == 0;
            if (!crowns) {
                collectJumps(origin, piece, land, path, captured, out);
            }

            if (crowns || !continues(origin, piece, land)) {
                List<Integer> squares = new ArrayList<>(path.size() + 1);
                for (int step : path) {
                    squares.add(squareOf(step));
                }
                squares.add(squareOf(land));

                List<Integer> victims = new ArrayList<>(captured.size());
                for (int victimIndex : captured) {
                    victims.add(squareOf(victimIndex));
                }
                out.add(new CheckersMove(squares, victims));
            }

            captured.remove(captured.size() - 1);
            path.remove(path.size() - 1);
            board[over] = victim;
        }

    }

    /** Whether another jump is available from {@code index}, with the board as it stands. */
    private boolean continues(int origin, byte piece, int index) {
        int row = index / 8;
        int column = index % 8;

        for (int[] direction : directionsFor(piece)) {
            int landRow = row + 2 * direction[0];
            int landColumn = column + 2 * direction[1];
            if (!onBoard(landRow, landColumn)) {
                continue;
            }
            int over = (row + direction[0]) * 8 + column + direction[1];
            int land = landRow * 8 + landColumn;

            byte victim = board[over];
            if (victim != EMPTY && ownerOf(victim) != sideToMove
                    && (board[land] == EMPTY || land == origin)) {
                return true;
            }
        }
        return false;
    }

    private void collectSteps(int index, byte piece, List<CheckersMove> out) {
        int row = index / 8;
        int column = index % 8;

        for (int[] direction : directionsFor(piece)) {
            int toRow = row + direction[0];
            int toColumn = column + direction[1];
            if (!onBoard(toRow, toColumn)) {
                continue;
            }
            int to = toRow * 8 + toColumn;
            if (board[to] == EMPTY) {
                out.add(new CheckersMove(List.of(squareOf(index), squareOf(to)), List.of()));
            }
        }
    }

    /** Men move only forward; kings move in all four diagonal directions. */
    private static int[][] directionsFor(byte piece) {
        return switch (piece) {
            case BLACK_MAN -> new int[][] {{1, -1}, {1, 1}};
            case WHITE_MAN -> new int[][] {{-1, -1}, {-1, 1}};
            default -> new int[][] {{1, -1}, {1, 1}, {-1, -1}, {-1, 1}};
        };
    }

    private static Player ownerOf(byte piece) {
        return piece == BLACK_MAN || piece == BLACK_KING ? Player.FIRST : Player.SECOND;
    }

    private static boolean isKing(byte piece) {
        return piece == BLACK_KING || piece == WHITE_KING;
    }

    @Override
    public void play(CheckersMove move) {
        int from = indexOf(move.from());
        int to = indexOf(move.to());
        byte piece = board[from];

        // Snapshotted before anything changes, and restored wholesale on undo. Unwinding the
        // hash by replaying the XORs backwards works right up until a promotion, where the
        // piece to put back is the man and the piece to remove is the king that arrived --
        // and an undo that gets that one case wrong corrupts the transposition table for
        // every position downstream of it.
        long hashBefore = hash;

        byte[] captured = new byte[move.captured().size()];
        for (int i = 0; i < captured.length; i++) {
            int square = indexOf(move.captured().get(i));
            captured[i] = board[square];
            hash ^= ZOBRIST.piece(captured[i], square);
            board[square] = EMPTY;
        }

        history.push(new Undo(move, captured, piece, reversible, hashBefore));

        hash ^= ZOBRIST.piece(piece, from);
        board[from] = EMPTY;

        byte arriving = piece;
        int toRow = to / 8;
        if (piece == BLACK_MAN && toRow == 7) {
            arriving = BLACK_KING;
        } else if (piece == WHITE_MAN && toRow == 0) {
            arriving = WHITE_KING;
        }
        board[to] = arriving;
        hash ^= ZOBRIST.piece(arriving, to);

        // The clock resets on anything irreversible. A king shuffle is reversible; a man
        // move is not, because men never go backwards.
        reversible = move.isCapture() || !isKing(piece) ? 0 : reversible + 1;

        sideToMove = sideToMove.opponent();
        hash ^= ZOBRIST.side();
        ply++;
        positions.add(hash);
    }

    @Override
    public void undo() {
        Undo undo = history.pop();
        positions.remove(positions.size() - 1);

        CheckersMove move = undo.move();
        int from = indexOf(move.from());
        int to = indexOf(move.to());

        board[to] = EMPTY;
        board[from] = undo.movedPiece();

        for (int i = 0; i < undo.capturedPieces().length; i++) {
            board[indexOf(move.captured().get(i))] = undo.capturedPieces()[i];
        }

        sideToMove = sideToMove.opponent();
        reversible = undo.reversible();
        hash = undo.hash();
        ply--;
    }

    @Override
    public Outcome outcome() {
        if (drawnByRepetitionOrInactivity()) {
            return Outcome.draw(reversible >= REVERSIBLE_LIMIT
                    ? "forty moves without a capture or a man move"
                    : "threefold repetition");
        }
        if (legalMoves().isEmpty()) {
            // No move at all -- either every piece is gone, or every piece is blocked. In
            // draughts both mean the same thing, and the player to move has lost.
            return Outcome.win(sideToMove.opponent(),
                    pieceCount(sideToMove) == 0 ? "no pieces left" : "no moves left");
        }
        return Outcome.ongoing();
    }

    private boolean drawnByRepetitionOrInactivity() {
        if (reversible >= REVERSIBLE_LIMIT) {
            return true;
        }
        int seen = 0;
        for (int i = positions.size() - 1; i >= 0 && i >= positions.size() - reversible - 1; i--) {
            if (positions.get(i) == hash && ++seen >= 3) {
                return true;
            }
        }
        return false;
    }

    @Override
    public long hash() {
        return hash;
    }

    @Override
    public Game<CheckersMove> copy() {
        Checkers copy = new Checkers();
        copy.board = board.clone();
        copy.sideToMove = sideToMove;
        copy.hash = hash;
        copy.ply = ply;
        copy.reversible = reversible;
        copy.positions.clear();
        copy.positions.addAll(positions);
        return copy;
    }

    /**
     * Material, advancement, and the two positional facts that decide draughts endgames.
     *
     * <p>A king is worth roughly one and three quarter men, not two: it moves in twice as
     * many directions but is still one piece, and a player with three men against two kings
     * is not lost. Men are worth more the closer they get to crowning, which is what makes
     * the engine push them. And holding the back rank matters, because an empty back rank is
     * a free crowning for the opponent.
     */
    @Override
    public int evaluate() {
        int score = 0;
        int myPieces = 0;
        int theirPieces = 0;

        for (int index = 0; index < 64; index++) {
            byte piece = board[index];
            if (piece == EMPTY) {
                continue;
            }
            Player owner = ownerOf(piece);
            int sign = owner == sideToMove ? 1 : -1;
            int row = index / 8;
            int column = index % 8;

            if (isKing(piece)) {
                score += sign * 175;
                // A king in the centre controls more squares than one in a corner.
                score += sign * (3 - Math.abs(3 - row) - Math.abs(3 - column) / 2) * 3;
            } else {
                score += sign * 100;
                int advancement = owner == Player.FIRST ? row : 7 - row;
                score += sign * advancement * advancement / 2;
                // The back rank, held, denies the opponent a crowning square.
                if (advancement == 0) {
                    score += sign * 6;
                }
            }

            if (owner == sideToMove) {
                myPieces++;
            } else {
                theirPieces++;
            }
        }

        // Ahead on material, trade pieces off; behind, keep them on. Expressed as a bonus
        // that grows as the board empties.
        if (myPieces != theirPieces) {
            int lead = myPieces - theirPieces;
            score += lead * (24 - myPieces - theirPieces) * 2;
        }
        return score;
    }

    private int pieceCount(Player player) {
        int count = 0;
        for (byte piece : board) {
            if (piece != EMPTY && ownerOf(piece) == player) {
                count++;
            }
        }
        return count;
    }

    @Override
    public int ply() {
        return ply;
    }

    @Override
    public int orderingHint(CheckersMove move) {
        // Longer captures first: they win more material and they narrow the tree fastest.
        return move.captured().size() * 100;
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
                byte piece = board[row * 8 + column];
                char symbol = switch (piece) {
                    case BLACK_MAN -> 'b';
                    case BLACK_KING -> 'B';
                    case WHITE_MAN -> 'w';
                    case WHITE_KING -> 'W';
                    default -> (row + column) % 2 == 1 ? '.' : ' ';
                };
                text.append(' ').append(symbol);
            }
            text.append(' ').append(8 - row).append('\n');
        }
        text.append("   a b c d e f g h\n");
        text.append("black ").append(pieceCount(Player.FIRST))
            .append("  white ").append(pieceCount(Player.SECOND))
            .append("  to move ").append(label(sideToMove)).append('\n');
        return text.toString();
    }

    @Override
    public String describe(CheckersMove move) {
        return move.toString();
    }

    @Override
    public CheckersMove parse(String text) {
        String trimmed = text.trim().toLowerCase().replace(" ", "");
        for (CheckersMove move : legalMoves()) {
            if (move.toString().equals(trimmed)) {
                return move;
            }
        }
        // A jump is often written with only its endpoints, the intermediate squares being
        // obvious to a player and not to a parser. Accept that form when it is unambiguous.
        for (CheckersMove move : legalMoves()) {
            String shorthand = move.from() + (move.isCapture() ? "x" : "-") + move.to();
            if (shorthand.equals(trimmed)) {
                return move;
            }
        }
        return null;
    }

    /** The piece on a numbered square, for tests: one of the constants below. */
    public char pieceAt(int square) {
        return switch (board[indexOf(square)]) {
            case BLACK_MAN -> 'b';
            case BLACK_KING -> 'B';
            case WHITE_MAN -> 'w';
            case WHITE_KING -> 'W';
            default -> '.';
        };
    }

    /** Clears the board, for constructing endgame positions in tests and tablebases. */
    public void clear() {
        java.util.Arrays.fill(board, EMPTY);
        history.clear();
        positions.clear();
        reversible = 0;
        ply = 0;
        hash = computeHash();
        positions.add(hash);
    }

    /** Places a piece: {@code b}, {@code B}, {@code w} or {@code W}. */
    public void place(int square, char piece) {
        board[indexOf(square)] = switch (piece) {
            case 'b' -> BLACK_MAN;
            case 'B' -> BLACK_KING;
            case 'w' -> WHITE_MAN;
            case 'W' -> WHITE_KING;
            default -> EMPTY;
        };
        hash = computeHash();
        positions.set(positions.size() - 1, hash);
    }

    /** Sets the side to move, for constructed positions. */
    public void setSideToMove(Player player) {
        sideToMove = player;
        hash = computeHash();
        positions.set(positions.size() - 1, hash);
    }

    public int pieces(Player player) {
        return pieceCount(player);
    }

    private long computeHash() {
        long value = 0;
        for (int index = 0; index < 64; index++) {
            if (board[index] != EMPTY) {
                value ^= ZOBRIST.piece(board[index], index);
            }
        }
        if (sideToMove == Player.SECOND) {
            value ^= ZOBRIST.side();
        }
        return value;
    }
}
