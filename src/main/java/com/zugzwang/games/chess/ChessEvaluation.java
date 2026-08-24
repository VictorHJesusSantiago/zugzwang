package com.zugzwang.games.chess;

import com.zugzwang.core.Player;

/**
 * A static evaluation of a chess position, in centipawns, from the side to move's view.
 *
 * <h2>Why it is tapered</h2>
 *
 * <p>Almost every positional fact in chess reverses between the opening and the endgame. A
 * king belongs behind a wall of pawns in the middlegame and in the middle of the board in the
 * endgame -- these are not different degrees of the same advice, they are opposites. A rook
 * pawn is nearly worthless early and can be the whole game late. A knight on the rim is
 * dreadful with queens on and perfectly reasonable without them.
 *
 * <p>So every term is scored twice, once for each phase, and the two are blended by how much
 * material is left. A single table would be wrong at both ends of the game, and tuning it
 * would only choose which end to be wrong at.
 */
final class ChessEvaluation {

    /** Indexed by piece type. A queen is worth slightly less than two rooks, as in practice. */
    static final int[] PIECE_VALUES = {0, 100, 320, 330, 500, 900, 0};

    private static final int[] ENDGAME_VALUES = {0, 120, 300, 330, 520, 920, 0};

    /** Phase weights: the game is "open" when this reaches zero. */
    private static final int[] PHASE_WEIGHTS = {0, 0, 1, 1, 2, 4, 0};
    private static final int TOTAL_PHASE = 24;

    // Tables are written from white's point of view with a1 bottom left, so they read the
    // way a board does. Black's are the same tables mirrored vertically.

    private static final int[] PAWN_MIDDLEGAME = {
          0,   0,   0,   0,   0,   0,   0,   0,
          5,  10,  10, -20, -20,  10,  10,   5,
          5,  -5, -10,   0,   0, -10,  -5,   5,
          0,   0,   0,  20,  20,   0,   0,   0,
          5,   5,  10,  25,  25,  10,   5,   5,
         10,  10,  20,  30,  30,  20,  10,  10,
         50,  50,  50,  50,  50,  50,  50,  50,
          0,   0,   0,   0,   0,   0,   0,   0,
    };

    private static final int[] PAWN_ENDGAME = {
          0,   0,   0,   0,   0,   0,   0,   0,
          0,   0,   0,   0,   0,   0,   0,   0,
         10,  10,  10,  10,  10,  10,  10,  10,
         20,  20,  20,  20,  20,  20,  20,  20,
         35,  35,  35,  35,  35,  35,  35,  35,
         60,  60,  60,  60,  60,  60,  60,  60,
         90,  90,  90,  90,  90,  90,  90,  90,
          0,   0,   0,   0,   0,   0,   0,   0,
    };

    private static final int[] KNIGHT_TABLE = {
        -50, -40, -30, -30, -30, -30, -40, -50,
        -40, -20,   0,   5,   5,   0, -20, -40,
        -30,   5,  10,  15,  15,  10,   5, -30,
        -30,   0,  15,  20,  20,  15,   0, -30,
        -30,   5,  15,  20,  20,  15,   5, -30,
        -30,   0,  10,  15,  15,  10,   0, -30,
        -40, -20,   0,   0,   0,   0, -20, -40,
        -50, -40, -30, -30, -30, -30, -40, -50,
    };

    private static final int[] BISHOP_TABLE = {
        -20, -10, -10, -10, -10, -10, -10, -20,
        -10,   5,   0,   0,   0,   0,   5, -10,
        -10,  10,  10,  10,  10,  10,  10, -10,
        -10,   0,  10,  10,  10,  10,   0, -10,
        -10,   5,   5,  10,  10,   5,   5, -10,
        -10,   0,   5,  10,  10,   5,   0, -10,
        -10,   0,   0,   0,   0,   0,   0, -10,
        -20, -10, -10, -10, -10, -10, -10, -20,
    };

    private static final int[] ROOK_TABLE = {
          0,   0,   5,  10,  10,   5,   0,   0,
         -5,   0,   0,   0,   0,   0,   0,  -5,
         -5,   0,   0,   0,   0,   0,   0,  -5,
         -5,   0,   0,   0,   0,   0,   0,  -5,
         -5,   0,   0,   0,   0,   0,   0,  -5,
         -5,   0,   0,   0,   0,   0,   0,  -5,
          5,  10,  10,  10,  10,  10,  10,   5,
          0,   0,   0,   0,   0,   0,   0,   0,
    };

    private static final int[] QUEEN_TABLE = {
        -20, -10, -10,  -5,  -5, -10, -10, -20,
        -10,   0,   5,   0,   0,   0,   0, -10,
        -10,   5,   5,   5,   5,   5,   0, -10,
          0,   0,   5,   5,   5,   5,   0,  -5,
         -5,   0,   5,   5,   5,   5,   0,  -5,
        -10,   0,   5,   5,   5,   5,   0, -10,
        -10,   0,   0,   0,   0,   0,   0, -10,
        -20, -10, -10,  -5,  -5, -10, -10, -20,
    };

    /** The king hides in the middlegame... */
    private static final int[] KING_MIDDLEGAME = {
         20,  30,  10,   0,   0,  10,  30,  20,
         20,  20,   0,   0,   0,   0,  20,  20,
        -10, -20, -20, -20, -20, -20, -20, -10,
        -20, -30, -30, -40, -40, -30, -30, -20,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
        -30, -40, -40, -50, -50, -40, -40, -30,
    };

    /** ...and comes out to fight once the queens are gone. */
    private static final int[] KING_ENDGAME = {
        -50, -30, -30, -30, -30, -30, -30, -50,
        -30, -30,   0,   0,   0,   0, -30, -30,
        -30, -10,  20,  30,  30,  20, -10, -30,
        -30, -10,  30,  40,  40,  30, -10, -30,
        -30, -10,  30,  40,  40,  30, -10, -30,
        -30, -10,  20,  30,  30,  20, -10, -30,
        -30, -20, -10,   0,   0, -10, -20, -30,
        -50, -40, -30, -20, -20, -30, -40, -50,
    };

    private static final int BISHOP_PAIR = 30;
    private static final int DOUBLED_PAWN = -18;
    private static final int ISOLATED_PAWN = -16;
    private static final int[] PASSED_PAWN_BY_RANK = {0, 8, 14, 26, 46, 76, 118, 0};
    private static final int ROOK_OPEN_FILE = 22;
    private static final int ROOK_HALF_OPEN_FILE = 10;
    private static final int SHIELD_PAWN = 9;

    private ChessEvaluation() {
    }

    static int evaluate(Chess game) {
        int[] board = game.squares();

        int phase = 0;
        int middlegame = 0;
        int endgame = 0;

        int[] pawnsOnFile = new int[16];        // 0..7 white, 8..15 black
        int[] minorCount = new int[2];
        int[] bishopCount = new int[2];
        int[] kingSquare = {-1, -1};

        for (int square = 0; square < 64; square++) {
            int piece = board[square];
            if (piece == Chess.EMPTY) {
                continue;
            }
            int type = Chess.type(piece);
            boolean white = Chess.white(piece);
            int side = white ? 0 : 1;
            int sign = white ? 1 : -1;
            int view = white ? square : square ^ 56;

            phase += PHASE_WEIGHTS[type];

            middlegame += sign * PIECE_VALUES[type];
            endgame += sign * ENDGAME_VALUES[type];

            switch (type) {
                case Chess.PAWN -> {
                    middlegame += sign * PAWN_MIDDLEGAME[view];
                    endgame += sign * PAWN_ENDGAME[view];
                    pawnsOnFile[side * 8 + Chess.file(square)]++;
                }
                case Chess.KNIGHT -> {
                    middlegame += sign * KNIGHT_TABLE[view];
                    endgame += sign * KNIGHT_TABLE[view];
                    minorCount[side]++;
                }
                case Chess.BISHOP -> {
                    middlegame += sign * BISHOP_TABLE[view];
                    endgame += sign * BISHOP_TABLE[view];
                    minorCount[side]++;
                    bishopCount[side]++;
                }
                case Chess.ROOK -> {
                    middlegame += sign * ROOK_TABLE[view];
                    endgame += sign * ROOK_TABLE[view];
                }
                case Chess.QUEEN -> {
                    middlegame += sign * QUEEN_TABLE[view];
                    endgame += sign * QUEEN_TABLE[view];
                }
                case Chess.KING -> {
                    middlegame += sign * KING_MIDDLEGAME[view];
                    endgame += sign * KING_ENDGAME[view];
                    kingSquare[side] = square;
                }
                default -> { }
            }
        }

        // --- pawn structure
        for (int side = 0; side < 2; side++) {
            int sign = side == 0 ? 1 : -1;
            for (int file = 0; file < 8; file++) {
                int count = pawnsOnFile[side * 8 + file];
                if (count == 0) {
                    continue;
                }
                if (count > 1) {
                    middlegame += sign * DOUBLED_PAWN * (count - 1);
                    endgame += sign * DOUBLED_PAWN * (count - 1);
                }
                boolean left = file > 0 && pawnsOnFile[side * 8 + file - 1] > 0;
                boolean right = file < 7 && pawnsOnFile[side * 8 + file + 1] > 0;
                if (!left && !right) {
                    middlegame += sign * ISOLATED_PAWN * count;
                    endgame += sign * ISOLATED_PAWN * count;
                }
            }
        }

        // --- passed pawns, bishop pair, rooks on open files
        for (int square = 0; square < 64; square++) {
            int piece = board[square];
            if (piece == Chess.EMPTY) {
                continue;
            }
            int type = Chess.type(piece);
            boolean white = Chess.white(piece);
            int sign = white ? 1 : -1;
            int side = white ? 0 : 1;
            int file = Chess.file(square);

            if (type == Chess.PAWN && isPassed(board, square, white)) {
                int advance = white ? Chess.rank(square) : 7 - Chess.rank(square);
                middlegame += sign * PASSED_PAWN_BY_RANK[advance] / 2;
                endgame += sign * PASSED_PAWN_BY_RANK[advance];
            }

            if (type == Chess.ROOK) {
                boolean ownPawns = pawnsOnFile[side * 8 + file] > 0;
                boolean enemyPawns = pawnsOnFile[(1 - side) * 8 + file] > 0;
                if (!ownPawns && !enemyPawns) {
                    middlegame += sign * ROOK_OPEN_FILE;
                } else if (!ownPawns) {
                    middlegame += sign * ROOK_HALF_OPEN_FILE;
                }
            }
        }

        for (int side = 0; side < 2; side++) {
            if (bishopCount[side] >= 2) {
                int sign = side == 0 ? 1 : -1;
                middlegame += sign * BISHOP_PAIR;
                endgame += sign * BISHOP_PAIR;
            }
        }

        // --- king safety, which only exists in the middlegame
        for (int side = 0; side < 2; side++) {
            if (kingSquare[side] < 0) {
                continue;
            }
            int sign = side == 0 ? 1 : -1;
            middlegame += sign * shieldBonus(board, kingSquare[side], side == 0);
        }

        int clamped = Math.min(phase, TOTAL_PHASE);
        int score = (middlegame * clamped + endgame * (TOTAL_PHASE - clamped)) / TOTAL_PHASE;

        // Everything above is written from white's point of view; the interface asks for the
        // side to move's. Doing this flip in one place, at the very end, is what keeps every
        // term above free of sign bookkeeping.
        return game.sideToMove() == Player.FIRST ? score : -score;
    }

    /** No enemy pawn ahead of it on its own file or either neighbouring file. */
    private static boolean isPassed(int[] board, int square, boolean white) {
        int file = Chess.file(square);
        int rank = Chess.rank(square);
        int enemyPawn = white ? Chess.PAWN + 6 : Chess.PAWN;

        for (int otherFile = Math.max(0, file - 1); otherFile <= Math.min(7, file + 1); otherFile++) {
            int from = white ? rank + 1 : 0;
            int to = white ? 7 : rank - 1;
            for (int otherRank = from; otherRank <= to; otherRank++) {
                if (board[otherRank * 8 + otherFile] == enemyPawn) {
                    return false;
                }
            }
        }
        return true;
    }

    /** Pawns standing directly in front of the king, which is most of what king safety is. */
    private static int shieldBonus(int[] board, int kingSquare, boolean white) {
        int pawn = white ? Chess.PAWN : Chess.PAWN + 6;
        int file = Chess.file(kingSquare);
        int rank = Chess.rank(kingSquare);
        int bonus = 0;

        for (int otherFile = Math.max(0, file - 1); otherFile <= Math.min(7, file + 1); otherFile++) {
            for (int step = 1; step <= 2; step++) {
                int otherRank = white ? rank + step : rank - step;
                if (otherRank < 0 || otherRank > 7) {
                    continue;
                }
                if (board[otherRank * 8 + otherFile] == pawn) {
                    bonus += step == 1 ? SHIELD_PAWN : SHIELD_PAWN / 2;
                    break;
                }
            }
        }
        return bonus;
    }
}
