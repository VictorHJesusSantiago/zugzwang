package com.zugzwang.tablebase;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.chess.Chess;
import com.zugzwang.games.chess.ChessMove;

/**
 * Three-piece chess endgames: two kings and one other piece.
 *
 * <p>King and queen against king, and king and rook against king -- the two endgames every
 * player learns first and the two an engine without a tablebase plays surprisingly badly,
 * because the win is long, entirely technical, and completely invisible to a material
 * evaluation that says {@code +9} on every move of it.
 *
 * <h2>Why only the queen and the rook</h2>
 *
 * <p>Because those are the domains that are <em>closed</em>. The only material change
 * available is the strong side losing its piece, and king against king is drawn by
 * insufficient material -- a terminal position, so the domain never leaks.
 *
 * <p>King and pawn against king is the obvious next one and it is not closed: the pawn
 * promotes, and the position lands in king and queen against king, which is a different set
 * of indices entirely. Solving it properly means solving both domains and having the first
 * consult the second. A solver pointed at an unclosed domain does not complain -- it treats
 * the escaping positions as having no successors, which is why {@link RetrogradeSolver}
 * refuses to continue when it finds one.
 *
 * <h2>Only one orientation is stored</h2>
 *
 * <p>The table holds positions where <em>white</em> has the extra piece. When a position with
 * black holding it is looked up, it is mirrored first -- colours swapped, board turned around.
 * Mirroring swaps the side to move along with everything else, so a value defined relative to
 * "the player to move" survives the trip unchanged and needs no negation. Half the table, and
 * no sign convention to get wrong.
 */
public final class ChessEndgameDomain implements TablebaseDomain<ChessMove> {

    private final int pieceType;
    private final String label;

    /** @param pieceType {@link Chess#QUEEN} or {@link Chess#ROOK} */
    public ChessEndgameDomain(int pieceType) {
        if (pieceType != Chess.QUEEN && pieceType != Chess.ROOK
                && pieceType != Chess.BISHOP && pieceType != Chess.KNIGHT) {
            throw new IllegalArgumentException(
                    "only queen, rook, bishop and knight endgames are closed under capture");
        }
        this.pieceType = pieceType;
        this.label = "K" + Chess.PIECE_LETTERS.charAt(pieceType) + "K";
    }

    public static ChessEndgameDomain queen() {
        return new ChessEndgameDomain(Chess.QUEEN);
    }

    public static ChessEndgameDomain rook() {
        return new ChessEndgameDomain(Chess.ROOK);
    }

    @Override
    public String name() {
        return label;
    }

    @Override
    public int size() {
        return 64 * 64 * 64 * 2;
    }

    @Override
    public String describe() {
        return label + " (" + size() + " indices, white holds the "
                + Character.toLowerCase(Chess.PIECE_LETTERS.charAt(pieceType)) + ")";
    }

    @Override
    public Game<ChessMove> position(int index) {
        int side = index & 1;
        int rest = index >> 1;
        int blackKing = rest & 63;
        int piece = (rest >> 6) & 63;
        int whiteKing = (rest >> 12) & 63;

        if (whiteKing == blackKing || whiteKing == piece || piece == blackKing) {
            return null;
        }
        // Kings never stand next to each other. Encodings produce it constantly.
        if (adjacent(whiteKing, blackKing)) {
            return null;
        }

        int[] board = new int[64];
        board[whiteKing] = Chess.KING;
        board[blackKing] = Chess.KING + 6;
        board[piece] = pieceType;

        Player toMove = side == 0 ? Player.FIRST : Player.SECOND;
        Chess game = Chess.fromPieces(board, toMove);

        // The side that just moved cannot have left its own king attacked, so a position
        // where the player not to move is in check never arose from a legal game.
        if (game.isAttacked(kingSquareOf(board, toMove.opponent()), toMove)) {
            return null;
        }
        return game;
    }

    private static int kingSquareOf(int[] board, Player player) {
        int king = player == Player.FIRST ? Chess.KING : Chess.KING + 6;
        for (int square = 0; square < 64; square++) {
            if (board[square] == king) {
                return square;
            }
        }
        return -1;
    }

    private static boolean adjacent(int first, int second) {
        int fileGap = Math.abs((first & 7) - (second & 7));
        int rankGap = Math.abs((first >> 3) - (second >> 3));
        return fileGap <= 1 && rankGap <= 1;
    }

    @Override
    public int index(Game<ChessMove> game) {
        if (!(game instanceof Chess position)) {
            return -1;
        }
        Chess candidate = position;

        int found = scan(candidate);
        if (found == Outside.NOT_THIS_MATERIAL) {
            return -1;
        }
        if (found == Outside.MIRRORED) {
            candidate = position.mirrored();
            if (scan(candidate) != Outside.DIRECT) {
                return -1;
            }
        }

        int whiteKing = -1;
        int blackKing = -1;
        int piece = -1;

        for (int square = 0; square < 64; square++) {
            int content = candidate.pieceAt(square);
            if (content == Chess.EMPTY) {
                continue;
            }
            if (content == Chess.KING) {
                whiteKing = square;
            } else if (content == Chess.KING + 6) {
                blackKing = square;
            } else {
                piece = square;
            }
        }

        int side = candidate.sideToMove() == Player.FIRST ? 0 : 1;
        return (((whiteKing << 6 | piece) << 6) | blackKing) << 1 | side;
    }

    private interface Outside {
        int DIRECT = 0;
        int MIRRORED = 1;
        int NOT_THIS_MATERIAL = 2;
    }

    /** Whether the position is this endgame, and if so which way round. */
    private int scan(Chess game) {
        int whiteKings = 0;
        int blackKings = 0;
        int whitePieces = 0;
        int blackPieces = 0;
        int others = 0;

        for (int square = 0; square < 64; square++) {
            int content = game.pieceAt(square);
            if (content == Chess.EMPTY) {
                continue;
            }
            if (content == Chess.KING) {
                whiteKings++;
            } else if (content == Chess.KING + 6) {
                blackKings++;
            } else if (content == pieceType) {
                whitePieces++;
            } else if (content == pieceType + 6) {
                blackPieces++;
            } else {
                others++;
            }
        }

        if (others > 0 || whiteKings != 1 || blackKings != 1
                || whitePieces + blackPieces != 1) {
            return Outside.NOT_THIS_MATERIAL;
        }
        // Castling rights and an en passant square cannot occur with this material, and if
        // they somehow do, the position is not the one the table was built for.
        if (game.castlingRights() != 0 || game.enPassantSquare() >= 0) {
            return Outside.NOT_THIS_MATERIAL;
        }
        return whitePieces == 1 ? Outside.DIRECT : Outside.MIRRORED;
    }
}
