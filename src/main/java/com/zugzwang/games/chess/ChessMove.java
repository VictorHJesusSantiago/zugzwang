package com.zugzwang.games.chess;

/**
 * A chess move: where from, where to, and which of the four irregular things it is.
 *
 * <p>Castling, en passant and promotion are flagged rather than inferred. Inferring them
 * from the board at the moment the move is played works, and it means the move cannot be
 * understood without the position it came from -- which breaks the opening book, where moves
 * are stored and read back later, and breaks the transposition table's best-move slot, where
 * a move saved for one position is offered as a guess in another.
 *
 * <p>Squares are {@code 0..63} with {@code 0} at a1 and {@code 63} at h8, so rank is
 * {@code square / 8} counting up from white's side, and file is {@code square % 8}.
 */
public record ChessMove(int from, int to, int promotion, Kind kind) {

    public enum Kind {
        QUIET,
        CAPTURE,
        DOUBLE_PAWN_PUSH,
        EN_PASSANT,
        CASTLE_KINGSIDE,
        CASTLE_QUEENSIDE,
        PROMOTION,
        PROMOTION_CAPTURE,
    }

    public static final int NO_PROMOTION = 0;

    public static ChessMove quiet(int from, int to) {
        return new ChessMove(from, to, NO_PROMOTION, Kind.QUIET);
    }

    public static ChessMove capture(int from, int to) {
        return new ChessMove(from, to, NO_PROMOTION, Kind.CAPTURE);
    }

    public boolean isCapture() {
        return kind == Kind.CAPTURE || kind == Kind.PROMOTION_CAPTURE || kind == Kind.EN_PASSANT;
    }

    public boolean isPromotion() {
        return kind == Kind.PROMOTION || kind == Kind.PROMOTION_CAPTURE;
    }

    public boolean isCastle() {
        return kind == Kind.CASTLE_KINGSIDE || kind == Kind.CASTLE_QUEENSIDE;
    }

    /** Long algebraic notation, as used by every engine protocol: {@code e2e4}, {@code a7a8q}. */
    public String coordinates() {
        StringBuilder text = new StringBuilder(5);
        text.append(fileOf(from)).append(rankOf(from));
        text.append(fileOf(to)).append(rankOf(to));
        if (isPromotion()) {
            text.append(Character.toLowerCase(Chess.PIECE_LETTERS.charAt(promotion)));
        }
        return text.toString();
    }

    static char fileOf(int square) {
        return (char) ('a' + square % 8);
    }

    static char rankOf(int square) {
        return (char) ('1' + square / 8);
    }

    /** Parses long algebraic notation into from, to and a promotion piece, ignoring the kind. */
    public static int[] parseCoordinates(String text) {
        String trimmed = text.trim().toLowerCase();
        if (trimmed.length() < 4 || trimmed.length() > 5) {
            return null;
        }
        int fromFile = trimmed.charAt(0) - 'a';
        int fromRank = trimmed.charAt(1) - '1';
        int toFile = trimmed.charAt(2) - 'a';
        int toRank = trimmed.charAt(3) - '1';

        if (fromFile < 0 || fromFile > 7 || fromRank < 0 || fromRank > 7
                || toFile < 0 || toFile > 7 || toRank < 0 || toRank > 7) {
            return null;
        }
        int promotion = 0;
        if (trimmed.length() == 5) {
            promotion = switch (trimmed.charAt(4)) {
                case 'n' -> Chess.KNIGHT;
                case 'b' -> Chess.BISHOP;
                case 'r' -> Chess.ROOK;
                case 'q' -> Chess.QUEEN;
                default -> -1;
            };
            if (promotion < 0) {
                return null;
            }
        }
        return new int[] {fromRank * 8 + fromFile, toRank * 8 + toFile, promotion};
    }

    @Override
    public String toString() {
        return coordinates();
    }
}
