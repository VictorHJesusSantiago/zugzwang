package com.zugzwang.games.chess;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;
import com.zugzwang.search.Tactical;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Chess, complete: castling, en passant, promotion, the fifty-move rule, threefold
 * repetition, insufficient material, stalemate and checkmate.
 *
 * <p>Represented as a plain array of sixty-four squares. Bitboards would be faster and this
 * is not where the interesting part of the project is; what matters is that the rules are
 * exactly right, and that is established the only way it can be -- by perft, which walks the
 * whole tree to a fixed depth and compares the leaf count against published numbers for
 * positions specifically chosen to break move generators.
 *
 * <p>The awkward rules are awkward for a reason. Each of them is a place where "obviously
 * correct" code is wrong:
 *
 * <ul>
 *   <li>Castling requires that the king is not in check, does not <em>pass through</em> an
 *       attacked square, and does not land on one. Checking only the destination is the
 *       common version and it is illegal.</li>
 *   <li>Castling rights are lost when the <em>rook</em> is captured on its original square,
 *       not only when it moves. A position where the rook is taken and the rights survive
 *       lets the engine castle with a piece that is not there.</li>
 *   <li>An en passant capture removes a pawn that is not on the destination square, which is
 *       the only move in chess that does that -- and it can leave the king in check along a
 *       rank, because it vacates two squares at once.</li>
 *   <li>Promotion is four moves, not one, and under-promotion to a knight is occasionally
 *       the only move that wins.</li>
 * </ul>
 */
public final class Chess implements Game<ChessMove>, Tactical<ChessMove> {

    public static final int EMPTY = 0;
    public static final int PAWN = 1;
    public static final int KNIGHT = 2;
    public static final int BISHOP = 3;
    public static final int ROOK = 4;
    public static final int QUEEN = 5;
    public static final int KING = 6;

    /** Indexed by piece code: {@code 1..6} white, {@code 7..12} black. */
    public static final String PIECE_LETTERS = ".PNBRQKpnbrqk";

    public static final int WHITE_KINGSIDE = 1;
    public static final int WHITE_QUEENSIDE = 2;
    public static final int BLACK_KINGSIDE = 4;
    public static final int BLACK_QUEENSIDE = 8;

    public static final String START_FEN =
            "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

    private static final int[] KNIGHT_OFFSETS = {-17, -15, -10, -6, 6, 10, 15, 17};
    private static final int[] KING_OFFSETS = {-9, -8, -7, -1, 1, 7, 8, 9};
    private static final int[] BISHOP_DIRECTIONS = {-9, -7, 7, 9};
    private static final int[] ROOK_DIRECTIONS = {-8, -1, 1, 8};

    // 13 piece codes, 64 squares; extras are 4 castling flags and 8 en passant files.
    private static final Zobrist ZOBRIST = new Zobrist(13, 64, 12);
    private static final int CASTLING_KEY = 0;
    private static final int EN_PASSANT_KEY = 4;

    private int[] board = new int[64];
    private Player sideToMove = Player.FIRST;
    private int castling;
    private int enPassant = -1;
    private int halfmoveClock;
    private int fullmove = 1;
    private long hash;
    private int ply;

    private final Deque<Undo> history = new ArrayDeque<>();
    private final List<Long> positions = new ArrayList<>();

    private record Undo(ChessMove move, int captured, int castling, int enPassant,
                        int halfmoveClock, long hash) {
    }

    public Chess() {
        this(START_FEN);
    }

    public Chess(String fen) {
        loadFen(fen);
    }

    // ------------------------------------------------------------------ geometry

    private static int fileOf(int square) {
        return square & 7;
    }

    private static int rankOf(int square) {
        return square >> 3;
    }

    private static boolean isWhite(int piece) {
        return piece >= PAWN && piece <= KING;
    }

    private static int typeOf(int piece) {
        return piece > KING ? piece - 6 : piece;
    }

    private static int colourIndex(int piece) {
        return isWhite(piece) ? 0 : 1;
    }

    private int pieceFor(Player player, int type) {
        return player == Player.FIRST ? type : type + 6;
    }

    private boolean isOwn(int piece, Player player) {
        return piece != EMPTY && (isWhite(piece) ? Player.FIRST : Player.SECOND) == player;
    }

    /**
     * Whether a step from {@code from} by {@code offset} stays on the board without wrapping.
     *
     * <p>A knight on h1 stepping by {@code +6} lands on b2 in a flat array, which is not a
     * knight move but is a perfectly valid array index. The file distance check is what stops
     * it, and it is the only geometry rule in this class.
     */
    private static boolean stepsCleanly(int from, int offset, int maxFileDistance) {
        int to = from + offset;
        if (to < 0 || to > 63) {
            return false;
        }
        return Math.abs(fileOf(to) - fileOf(from)) <= maxFileDistance;
    }

    // ------------------------------------------------------------------ the interface

    @Override
    public String name() {
        return "chess";
    }

    @Override
    public Player sideToMove() {
        return sideToMove;
    }

    @Override
    public List<ChessMove> legalMoves() {
        if (drawnWithoutMoving()) {
            return List.of();
        }
        List<ChessMove> moves = new ArrayList<>(48);
        for (ChessMove move : pseudoLegalMoves(false)) {
            if (isLegal(move)) {
                moves.add(move);
            }
        }
        return moves;
    }

    @Override
    public List<ChessMove> noisyMoves() {
        List<ChessMove> moves = new ArrayList<>(16);
        for (ChessMove move : pseudoLegalMoves(true)) {
            if (isLegal(move)) {
                moves.add(move);
            }
        }
        return moves;
    }

    /**
     * Plays the move, asks whether our own king is now attacked, and takes it back.
     *
     * <p>Slower than computing pins and check evasions directly, and immune to the entire
     * class of bug that comes with them. Pin detection has to handle a pinned piece capturing
     * its pinner, a king moving along the ray it is checked on, and the en passant capture
     * that removes two pieces from one rank at once. Playing the move and looking is
     * incapable of getting any of those wrong.
     */
    private boolean isLegal(ChessMove move) {
        Player mover = sideToMove;
        applyMove(move);
        boolean legal = !isAttacked(kingSquare(mover), mover.opponent());
        revertMove();
        return legal;
    }

    private int kingSquare(Player player) {
        int king = pieceFor(player, KING);
        for (int square = 0; square < 64; square++) {
            if (board[square] == king) {
                return square;
            }
        }
        return -1;
    }

    /** Whether {@code square} is attacked by any piece of {@code attacker}. */
    public boolean isAttacked(int square, Player attacker) {
        if (square < 0) {
            return false;
        }

        // Pawns. Note the direction: a white pawn on the square below attacks upwards, so to
        // find white attackers of this square we look down-left and down-right from it.
        int pawn = pieceFor(attacker, PAWN);
        int backwards = attacker == Player.FIRST ? -8 : 8;
        for (int side : new int[] {-1, 1}) {
            int offset = backwards + side;
            if (stepsCleanly(square, offset, 1) && board[square + offset] == pawn) {
                return true;
            }
        }

        int knight = pieceFor(attacker, KNIGHT);
        for (int offset : KNIGHT_OFFSETS) {
            if (stepsCleanly(square, offset, 2) && board[square + offset] == knight) {
                return true;
            }
        }

        int king = pieceFor(attacker, KING);
        for (int offset : KING_OFFSETS) {
            if (stepsCleanly(square, offset, 1) && board[square + offset] == king) {
                return true;
            }
        }

        int bishop = pieceFor(attacker, BISHOP);
        int rook = pieceFor(attacker, ROOK);
        int queen = pieceFor(attacker, QUEEN);

        for (int direction : BISHOP_DIRECTIONS) {
            int found = firstPieceAlong(square, direction, 1);
            if (found == bishop || found == queen) {
                return true;
            }
        }
        for (int direction : ROOK_DIRECTIONS) {
            int found = firstPieceAlong(square, direction, direction == 1 || direction == -1 ? 1 : 0);
            if (found == rook || found == queen) {
                return true;
            }
        }
        return false;
    }

    /** The first non-empty square along a ray, or {@link #EMPTY} if the ray runs off. */
    private int firstPieceAlong(int from, int direction, int maxFileStep) {
        int square = from;
        while (true) {
            if (!stepsCleanly(square, direction, maxFileStep)) {
                return EMPTY;
            }
            square += direction;
            if (board[square] != EMPTY) {
                return board[square];
            }
        }
    }

    public boolean inCheck() {
        return isAttacked(kingSquare(sideToMove), sideToMove.opponent());
    }

    @Override
    public boolean forced() {
        return inCheck();
    }

    @Override
    public boolean nullMoveSafe() {
        if (inCheck()) {
            return false;
        }
        // Zugzwang lives in king and pawn endgames, where passing would be a relief rather
        // than a concession, and the null move's whole premise fails. Requiring a piece is
        // the standard, cheap guard against it.
        for (int square = 0; square < 64; square++) {
            int piece = board[square];
            if (piece != EMPTY && isOwn(piece, sideToMove)) {
                int type = typeOf(piece);
                if (type != PAWN && type != KING) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public void playNull() {
        history.push(new Undo(null, EMPTY, castling, enPassant, halfmoveClock, hash));
        clearEnPassant();
        sideToMove = sideToMove.opponent();
        hash ^= ZOBRIST.side();
        ply++;
    }

    @Override
    public void undoNull() {
        Undo undo = history.pop();
        castling = undo.castling();
        enPassant = undo.enPassant();
        halfmoveClock = undo.halfmoveClock();
        hash = undo.hash();
        sideToMove = sideToMove.opponent();
        ply--;
    }

    // ------------------------------------------------------------------ move generation

    private List<ChessMove> pseudoLegalMoves(boolean noisyOnly) {
        List<ChessMove> moves = new ArrayList<>(noisyOnly ? 16 : 48);

        for (int from = 0; from < 64; from++) {
            int piece = board[from];
            if (piece == EMPTY || !isOwn(piece, sideToMove)) {
                continue;
            }
            switch (typeOf(piece)) {
                case PAWN -> pawnMoves(from, moves, noisyOnly);
                case KNIGHT -> stepMoves(from, KNIGHT_OFFSETS, 2, moves, noisyOnly);
                case BISHOP -> slideMoves(from, BISHOP_DIRECTIONS, moves, noisyOnly);
                case ROOK -> slideMoves(from, ROOK_DIRECTIONS, moves, noisyOnly);
                case QUEEN -> {
                    slideMoves(from, BISHOP_DIRECTIONS, moves, noisyOnly);
                    slideMoves(from, ROOK_DIRECTIONS, moves, noisyOnly);
                }
                case KING -> {
                    stepMoves(from, KING_OFFSETS, 1, moves, noisyOnly);
                    if (!noisyOnly) {
                        castlingMoves(from, moves);
                    }
                }
                default -> throw new IllegalStateException("unknown piece " + piece);
            }
        }
        return moves;
    }

    private void pawnMoves(int from, List<ChessMove> moves, boolean noisyOnly) {
        int forward = sideToMove == Player.FIRST ? 8 : -8;
        int startRank = sideToMove == Player.FIRST ? 1 : 6;
        int promotionRank = sideToMove == Player.FIRST ? 7 : 0;

        int ahead = from + forward;
        if (ahead >= 0 && ahead < 64 && board[ahead] == EMPTY) {
            if (rankOf(ahead) == promotionRank) {
                addPromotions(from, ahead, false, moves);
            } else if (!noisyOnly) {
                moves.add(ChessMove.quiet(from, ahead));

                int twoAhead = ahead + forward;
                if (rankOf(from) == startRank && board[twoAhead] == EMPTY) {
                    moves.add(new ChessMove(from, twoAhead, ChessMove.NO_PROMOTION,
                            ChessMove.Kind.DOUBLE_PAWN_PUSH));
                }
            }
        }

        for (int side : new int[] {-1, 1}) {
            int offset = forward + side;
            if (!stepsCleanly(from, offset, 1)) {
                continue;
            }
            int to = from + offset;
            int target = board[to];

            if (target != EMPTY && !isOwn(target, sideToMove)) {
                if (rankOf(to) == promotionRank) {
                    addPromotions(from, to, true, moves);
                } else {
                    moves.add(ChessMove.capture(from, to));
                }
            } else if (to == enPassant && target == EMPTY) {
                moves.add(new ChessMove(from, to, ChessMove.NO_PROMOTION,
                        ChessMove.Kind.EN_PASSANT));
            }
        }
    }

    /**
     * All four promotions, never just the queen.
     *
     * <p>Generating only the queen is nearly always right and occasionally loses a game:
     * there are positions where promoting to a knight with check is the only move that wins,
     * and positions where promoting to a rook is the only move that does not stalemate.
     */
    private void addPromotions(int from, int to, boolean capture, List<ChessMove> moves) {
        ChessMove.Kind kind = capture
                ? ChessMove.Kind.PROMOTION_CAPTURE : ChessMove.Kind.PROMOTION;
        for (int piece : new int[] {QUEEN, ROOK, BISHOP, KNIGHT}) {
            moves.add(new ChessMove(from, to, piece, kind));
        }
    }

    private void stepMoves(int from, int[] offsets, int maxFileDistance,
                           List<ChessMove> moves, boolean noisyOnly) {
        for (int offset : offsets) {
            if (!stepsCleanly(from, offset, maxFileDistance)) {
                continue;
            }
            int to = from + offset;
            int target = board[to];
            if (target == EMPTY) {
                if (!noisyOnly) {
                    moves.add(ChessMove.quiet(from, to));
                }
            } else if (!isOwn(target, sideToMove)) {
                moves.add(ChessMove.capture(from, to));
            }
        }
    }

    private void slideMoves(int from, int[] directions, List<ChessMove> moves, boolean noisyOnly) {
        for (int direction : directions) {
            int square = from;
            int maxFileStep = direction == 1 || direction == -1 ? 1
                    : direction == 8 || direction == -8 ? 0 : 1;

            while (stepsCleanly(square, direction, maxFileStep)) {
                square += direction;
                int target = board[square];
                if (target == EMPTY) {
                    if (!noisyOnly) {
                        moves.add(ChessMove.quiet(from, square));
                    }
                    continue;
                }
                if (!isOwn(target, sideToMove)) {
                    moves.add(ChessMove.capture(from, square));
                }
                break;
            }
        }
    }

    /**
     * Castling, with all three attack conditions.
     *
     * <p>The king may not be in check, may not pass through an attacked square, and may not
     * land on one. Only the last of the three is caught by the ordinary legality filter,
     * because only the last is a square the king actually occupies at the end of the move --
     * which is exactly why the other two have to be checked here, explicitly.
     */
    private void castlingMoves(int from, List<ChessMove> moves) {
        boolean white = sideToMove == Player.FIRST;
        int kingSquare = white ? 4 : 60;
        if (from != kingSquare) {
            return;
        }

        Player enemy = sideToMove.opponent();
        if (isAttacked(kingSquare, enemy)) {
            return;
        }

        int kingsideFlag = white ? WHITE_KINGSIDE : BLACK_KINGSIDE;
        if ((castling & kingsideFlag) != 0
                && board[kingSquare + 1] == EMPTY && board[kingSquare + 2] == EMPTY
                && !isAttacked(kingSquare + 1, enemy)) {
            moves.add(new ChessMove(kingSquare, kingSquare + 2, ChessMove.NO_PROMOTION,
                    ChessMove.Kind.CASTLE_KINGSIDE));
        }

        int queensideFlag = white ? WHITE_QUEENSIDE : BLACK_QUEENSIDE;
        if ((castling & queensideFlag) != 0
                && board[kingSquare - 1] == EMPTY && board[kingSquare - 2] == EMPTY
                // b1 and b8 must be empty for the rook to pass, but may be attacked: the
                // king never stands there.
                && board[kingSquare - 3] == EMPTY
                && !isAttacked(kingSquare - 1, enemy)) {
            moves.add(new ChessMove(kingSquare, kingSquare - 2, ChessMove.NO_PROMOTION,
                    ChessMove.Kind.CASTLE_QUEENSIDE));
        }
    }

    // ------------------------------------------------------------------ making moves

    @Override
    public void play(ChessMove move) {
        applyMove(move);
        positions.add(hash);
    }

    @Override
    public void undo() {
        positions.remove(positions.size() - 1);
        revertMove();
    }

    private void applyMove(ChessMove move) {
        int piece = board[move.from()];
        int captured = move.kind() == ChessMove.Kind.EN_PASSANT
                ? board[enPassantVictim(move.to())]
                : board[move.to()];

        history.push(new Undo(move, captured, castling, enPassant, halfmoveClock, hash));

        clearEnPassant();

        removePiece(move.from());
        if (captured != EMPTY) {
            removePiece(move.kind() == ChessMove.Kind.EN_PASSANT
                    ? enPassantVictim(move.to()) : move.to());
        }

        int arriving = move.isPromotion() ? pieceFor(sideToMove, move.promotion()) : piece;
        putPiece(move.to(), arriving);

        if (move.kind() == ChessMove.Kind.CASTLE_KINGSIDE) {
            int rookFrom = move.from() + 3;
            int rook = board[rookFrom];
            removePiece(rookFrom);
            putPiece(move.from() + 1, rook);
        } else if (move.kind() == ChessMove.Kind.CASTLE_QUEENSIDE) {
            int rookFrom = move.from() - 4;
            int rook = board[rookFrom];
            removePiece(rookFrom);
            putPiece(move.from() - 1, rook);
        }

        if (move.kind() == ChessMove.Kind.DOUBLE_PAWN_PUSH) {
            enPassant = (move.from() + move.to()) / 2;
            hash ^= ZOBRIST.extra(EN_PASSANT_KEY + fileOf(enPassant));
        }

        updateCastlingRights(move, piece, captured);

        // The fifty-move clock resets on a pawn move or a capture, and on nothing else.
        halfmoveClock = typeOf(piece) == PAWN || captured != EMPTY ? 0 : halfmoveClock + 1;

        if (sideToMove == Player.SECOND) {
            fullmove++;
        }
        sideToMove = sideToMove.opponent();
        hash ^= ZOBRIST.side();
        ply++;
    }

    private void revertMove() {
        Undo undo = history.pop();
        ChessMove move = undo.move();

        sideToMove = sideToMove.opponent();
        if (sideToMove == Player.SECOND) {
            fullmove--;
        }

        int arriving = board[move.to()];
        board[move.to()] = EMPTY;
        board[move.from()] = move.isPromotion() ? pieceFor(sideToMove, PAWN) : arriving;

        if (undo.captured() != EMPTY) {
            int square = move.kind() == ChessMove.Kind.EN_PASSANT
                    ? enPassantVictim(move.to()) : move.to();
            board[square] = undo.captured();
        }

        if (move.kind() == ChessMove.Kind.CASTLE_KINGSIDE) {
            board[move.from() + 3] = board[move.from() + 1];
            board[move.from() + 1] = EMPTY;
        } else if (move.kind() == ChessMove.Kind.CASTLE_QUEENSIDE) {
            board[move.from() - 4] = board[move.from() - 1];
            board[move.from() - 1] = EMPTY;
        }

        castling = undo.castling();
        enPassant = undo.enPassant();
        halfmoveClock = undo.halfmoveClock();
        hash = undo.hash();
        ply--;
    }

    /** The square the pawn captured en passant actually stands on. */
    private int enPassantVictim(int target) {
        return sideToMove == Player.FIRST ? target - 8 : target + 8;
    }

    private void removePiece(int square) {
        int piece = board[square];
        if (piece != EMPTY) {
            hash ^= ZOBRIST.piece(piece, square);
            board[square] = EMPTY;
        }
    }

    private void putPiece(int square, int piece) {
        board[square] = piece;
        hash ^= ZOBRIST.piece(piece, square);
    }

    private void clearEnPassant() {
        if (enPassant >= 0) {
            hash ^= ZOBRIST.extra(EN_PASSANT_KEY + fileOf(enPassant));
            enPassant = -1;
        }
    }

    /**
     * Withdraws castling rights, including the case everyone forgets.
     *
     * <p>Rights go when the king moves and when the rook moves -- and also when the rook is
     * <em>captured on its original square</em>, which is the third case and the one that is
     * usually missing. Without it the engine believes it can still castle with a rook that
     * was taken twenty moves ago, generates the move, and plays a position that does not
     * exist.
     */
    private void updateCastlingRights(ChessMove move, int piece, int captured) {
        int before = castling;

        if (typeOf(piece) == KING) {
            castling &= isWhite(piece) ? ~(WHITE_KINGSIDE | WHITE_QUEENSIDE)
                    : ~(BLACK_KINGSIDE | BLACK_QUEENSIDE);
        }

        castling &= ~rightsLostAt(move.from());
        castling &= ~rightsLostAt(move.to());

        if (before != castling) {
            for (int flag = 0; flag < 4; flag++) {
                int bit = 1 << flag;
                if ((before & bit) != (castling & bit)) {
                    hash ^= ZOBRIST.extra(CASTLING_KEY + flag);
                }
            }
        }
    }

    private static int rightsLostAt(int square) {
        return switch (square) {
            case 0 -> WHITE_QUEENSIDE;
            case 7 -> WHITE_KINGSIDE;
            case 56 -> BLACK_QUEENSIDE;
            case 63 -> BLACK_KINGSIDE;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------ outcome

    @Override
    public Outcome outcome() {
        if (halfmoveClock >= 100) {
            return Outcome.draw("fifty-move rule");
        }
        if (isThreefold()) {
            return Outcome.draw("threefold repetition");
        }
        if (hasInsufficientMaterial()) {
            return Outcome.draw("insufficient material");
        }
        if (!legalMovesExist()) {
            return inCheck()
                    ? Outcome.win(sideToMove.opponent(), "checkmate")
                    : Outcome.draw("stalemate");
        }
        return Outcome.ongoing();
    }

    private boolean drawnWithoutMoving() {
        return halfmoveClock >= 100 || isThreefold() || hasInsufficientMaterial();
    }

    private boolean legalMovesExist() {
        for (ChessMove move : pseudoLegalMoves(false)) {
            if (isLegal(move)) {
                return true;
            }
        }
        return false;
    }

    private boolean isThreefold() {
        int seen = 0;
        int limit = Math.max(0, positions.size() - halfmoveClock - 1);
        for (int i = positions.size() - 1; i >= limit; i--) {
            if (positions.get(i) == hash && ++seen >= 3) {
                return true;
            }
        }
        return false;
    }

    /**
     * The material combinations from which nobody can force checkmate.
     *
     * <p>King against king, king and one minor piece against king, and king and bishop
     * against king and bishop on the same colour. A single pawn is enough to exclude the
     * rule, because it can promote.
     */
    private boolean hasInsufficientMaterial() {
        int minorCount = 0;
        int lightBishops = 0;
        int darkBishops = 0;

        for (int square = 0; square < 64; square++) {
            int piece = board[square];
            if (piece == EMPTY) {
                continue;
            }
            int type = typeOf(piece);
            switch (type) {
                case KING -> { }
                case BISHOP -> {
                    minorCount++;
                    if ((fileOf(square) + rankOf(square)) % 2 == 0) {
                        darkBishops++;
                    } else {
                        lightBishops++;
                    }
                }
                case KNIGHT -> minorCount++;
                default -> {
                    return false;   // a pawn, rook or queen is always enough
                }
            }
        }

        if (minorCount <= 1) {
            return true;
        }
        // Two bishops, both on the same colour, can never cover the squares they need.
        return minorCount == 2 && (lightBishops == 2 || darkBishops == 2);
    }

    @Override
    public long hash() {
        return hash;
    }

    @Override
    public int ply() {
        return ply;
    }

    @Override
    public Game<ChessMove> copy() {
        Chess copy = new Chess(fen());
        copy.ply = ply;
        copy.positions.clear();
        copy.positions.addAll(positions);
        return copy;
    }

    @Override
    public int evaluate() {
        return ChessEvaluation.evaluate(this);
    }

    @Override
    public int orderingHint(ChessMove move) {
        if (move.isPromotion()) {
            return 900 + (move.promotion() == QUEEN ? 100 : 0);
        }
        if (!move.isCapture()) {
            return 0;
        }
        // Most valuable victim, least valuable attacker. A pawn taking a queen is examined
        // long before a queen taking a pawn, because the first is almost always good and the
        // second almost always needs proving.
        int victim = move.kind() == ChessMove.Kind.EN_PASSANT
                ? PAWN : typeOf(board[move.to()]);
        int attacker = typeOf(board[move.from()]);
        return 100 + ChessEvaluation.PIECE_VALUES[victim] * 10 - ChessEvaluation.PIECE_VALUES[attacker];
    }

    @Override
    public String label(Player player) {
        return player == Player.FIRST ? "white" : "black";
    }

    // ------------------------------------------------------------------ notation

    @Override
    public String describe(ChessMove move) {
        return san(move);
    }

    /**
     * Standard algebraic notation, with the disambiguation rules.
     *
     * <p>When two pieces of the same kind can reach a square, the file distinguishes them if
     * it can, the rank if the file cannot, and both if neither does alone -- which happens
     * with three queens on the board and is the case an implementation always forgets.
     */
    public String san(ChessMove move) {
        if (move.kind() == ChessMove.Kind.CASTLE_KINGSIDE) {
            return withCheckMarker(move, "O-O");
        }
        if (move.kind() == ChessMove.Kind.CASTLE_QUEENSIDE) {
            return withCheckMarker(move, "O-O-O");
        }

        int piece = board[move.from()];
        int type = typeOf(piece);
        StringBuilder text = new StringBuilder();

        if (type == PAWN) {
            if (move.isCapture()) {
                text.append(ChessMove.fileOf(move.from())).append('x');
            }
        } else {
            text.append(PIECE_LETTERS.charAt(type));

            String file = "";
            String rank = "";
            boolean ambiguous = false;
            for (ChessMove other : legalMoves()) {
                if (other.to() != move.to() || other.from() == move.from()
                        || typeOf(board[other.from()]) != type) {
                    continue;
                }
                ambiguous = true;
                if (fileOf(other.from()) == fileOf(move.from())) {
                    rank = String.valueOf(ChessMove.rankOf(move.from()));
                } else {
                    file = String.valueOf(ChessMove.fileOf(move.from()));
                }
            }
            if (ambiguous && file.isEmpty() && rank.isEmpty()) {
                file = String.valueOf(ChessMove.fileOf(move.from()));
            }
            text.append(file).append(rank);

            if (move.isCapture()) {
                text.append('x');
            }
        }

        text.append(ChessMove.fileOf(move.to())).append(ChessMove.rankOf(move.to()));

        if (move.isPromotion()) {
            text.append('=').append(PIECE_LETTERS.charAt(move.promotion()));
        }
        return withCheckMarker(move, text.toString());
    }

    private String withCheckMarker(ChessMove move, String text) {
        applyMove(move);
        boolean check = inCheck();
        boolean mate = check && !legalMovesExist();
        revertMove();
        return text + (mate ? "#" : check ? "+" : "");
    }

    @Override
    public ChessMove parse(String text) {
        String trimmed = text.trim();
        for (ChessMove move : legalMoves()) {
            if (move.coordinates().equalsIgnoreCase(trimmed) || san(move).equals(trimmed)) {
                return move;
            }
        }
        // Notation in the wild often omits the check marker.
        for (ChessMove move : legalMoves()) {
            String san = san(move).replace("+", "").replace("#", "");
            if (san.equals(trimmed)) {
                return move;
            }
        }
        return null;
    }

    @Override
    public String render() {
        StringBuilder text = new StringBuilder("   a b c d e f g h\n");
        for (int rank = 7; rank >= 0; rank--) {
            text.append(rank + 1).append(' ');
            for (int file = 0; file < 8; file++) {
                int piece = board[rank * 8 + file];
                text.append(' ').append(piece == EMPTY ? '.' : PIECE_LETTERS.charAt(piece));
            }
            text.append(' ').append(rank + 1).append('\n');
        }
        text.append("   a b c d e f g h\n");
        text.append(fen()).append('\n');
        return text.toString();
    }

    // ------------------------------------------------------------------ FEN

    /** Reads Forsyth-Edwards notation, the standard way to name a chess position. */
    public void loadFen(String fen) {
        String[] fields = fen.trim().split("\\s+");
        if (fields.length < 4) {
            throw new IllegalArgumentException("not a FEN: " + fen);
        }

        board = new int[64];
        int rank = 7;
        int file = 0;
        for (char symbol : fields[0].toCharArray()) {
            if (symbol == '/') {
                rank--;
                file = 0;
            } else if (Character.isDigit(symbol)) {
                file += symbol - '0';
            } else {
                int piece = PIECE_LETTERS.indexOf(symbol);
                if (piece <= 0) {
                    throw new IllegalArgumentException("unknown piece '" + symbol + "' in " + fen);
                }
                board[rank * 8 + file++] = piece;
            }
        }

        sideToMove = fields[1].equals("w") ? Player.FIRST : Player.SECOND;

        castling = 0;
        if (fields[2].contains("K")) {
            castling |= WHITE_KINGSIDE;
        }
        if (fields[2].contains("Q")) {
            castling |= WHITE_QUEENSIDE;
        }
        if (fields[2].contains("k")) {
            castling |= BLACK_KINGSIDE;
        }
        if (fields[2].contains("q")) {
            castling |= BLACK_QUEENSIDE;
        }

        enPassant = fields[3].equals("-") ? -1
                : (fields[3].charAt(1) - '1') * 8 + (fields[3].charAt(0) - 'a');

        halfmoveClock = fields.length > 4 ? Integer.parseInt(fields[4]) : 0;
        fullmove = fields.length > 5 ? Integer.parseInt(fields[5]) : 1;

        history.clear();
        positions.clear();
        ply = 0;
        hash = computeHash();
        positions.add(hash);
    }

    public String fen() {
        StringBuilder text = new StringBuilder();
        for (int rank = 7; rank >= 0; rank--) {
            int empty = 0;
            for (int file = 0; file < 8; file++) {
                int piece = board[rank * 8 + file];
                if (piece == EMPTY) {
                    empty++;
                    continue;
                }
                if (empty > 0) {
                    text.append(empty);
                    empty = 0;
                }
                text.append(PIECE_LETTERS.charAt(piece));
            }
            if (empty > 0) {
                text.append(empty);
            }
            if (rank > 0) {
                text.append('/');
            }
        }

        text.append(sideToMove == Player.FIRST ? " w " : " b ");

        StringBuilder rights = new StringBuilder();
        if ((castling & WHITE_KINGSIDE) != 0) {
            rights.append('K');
        }
        if ((castling & WHITE_QUEENSIDE) != 0) {
            rights.append('Q');
        }
        if ((castling & BLACK_KINGSIDE) != 0) {
            rights.append('k');
        }
        if ((castling & BLACK_QUEENSIDE) != 0) {
            rights.append('q');
        }
        text.append(rights.isEmpty() ? "-" : rights);

        text.append(' ');
        text.append(enPassant < 0 ? "-"
                : "" + ChessMove.fileOf(enPassant) + ChessMove.rankOf(enPassant));
        text.append(' ').append(halfmoveClock).append(' ').append(fullmove);
        return text.toString();
    }

    private long computeHash() {
        long value = 0;
        for (int square = 0; square < 64; square++) {
            if (board[square] != EMPTY) {
                value ^= ZOBRIST.piece(board[square], square);
            }
        }
        if (sideToMove == Player.SECOND) {
            value ^= ZOBRIST.side();
        }
        for (int flag = 0; flag < 4; flag++) {
            if ((castling & (1 << flag)) != 0) {
                value ^= ZOBRIST.extra(CASTLING_KEY + flag);
            }
        }
        if (enPassant >= 0) {
            value ^= ZOBRIST.extra(EN_PASSANT_KEY + fileOf(enPassant));
        }
        return value;
    }

    /**
     * Builds a position directly from a board array, with no castling rights and no en
     * passant square.
     *
     * <p>Exists for the tablebase, which constructs hundreds of thousands of positions and
     * cannot afford to render each one to FEN and parse it back.
     */
    public static Chess fromPieces(int[] squares, Player sideToMove) {
        if (squares.length != 64) {
            throw new IllegalArgumentException("a chessboard has 64 squares");
        }
        Chess game = new Chess(START_FEN);
        game.board = squares.clone();
        game.sideToMove = sideToMove;
        game.castling = 0;
        game.enPassant = -1;
        game.halfmoveClock = 0;
        game.fullmove = 1;
        game.history.clear();
        game.positions.clear();
        game.ply = 0;
        game.hash = game.computeHash();
        game.positions.add(game.hash);
        return game;
    }

    /**
     * The same position with the colours swapped and the board turned around.
     *
     * <p>An endgame is the same endgame whichever colour holds the extra piece, so a
     * tablebase only ever needs to store one of the two orientations. Mirroring swaps the
     * colours <em>and</em> the side to move, which means a result relative to "the player to
     * move" carries across unchanged -- no negation anywhere, which is the point of defining
     * every value in this engine that way.
     */
    public Chess mirrored() {
        int[] flipped = new int[64];
        for (int square = 0; square < 64; square++) {
            int piece = board[square];
            if (piece == EMPTY) {
                continue;
            }
            int swapped = isWhite(piece) ? piece + 6 : piece - 6;
            flipped[square ^ 56] = swapped;
        }

        Chess mirror = fromPieces(flipped, sideToMove.opponent());
        mirror.castling = ((castling & (WHITE_KINGSIDE | WHITE_QUEENSIDE)) << 2)
                | ((castling & (BLACK_KINGSIDE | BLACK_QUEENSIDE)) >> 2);
        mirror.enPassant = enPassant < 0 ? -1 : enPassant ^ 56;
        mirror.halfmoveClock = halfmoveClock;
        mirror.fullmove = fullmove;
        mirror.hash = mirror.computeHash();
        mirror.positions.set(0, mirror.hash);
        return mirror;
    }

    // ------------------------------------------------------------------ accessors

    /** The piece code on a square, {@code 0} for empty. */
    public int pieceAt(int square) {
        return board[square];
    }

    public int castlingRights() {
        return castling;
    }

    public int enPassantSquare() {
        return enPassant;
    }

    public int halfmoveClock() {
        return halfmoveClock;
    }

    /** The raw board, for the evaluation to scan without a method call per square. */
    int[] squares() {
        return board;
    }

    static int type(int piece) {
        return typeOf(piece);
    }

    static boolean white(int piece) {
        return isWhite(piece);
    }

    static int file(int square) {
        return fileOf(square);
    }

    static int rank(int square) {
        return rankOf(square);
    }
}
