package com.zugzwang.core;

import java.util.Random;

/**
 * Fixed random keys for incremental position hashing.
 *
 * <p>The idea is that a position's hash is the XOR of one key per (piece, square) it
 * contains, plus keys for the side to move and any other state. Because XOR is its own
 * inverse, moving a piece costs two XORs rather than a rescan of the board, which is what
 * makes a transposition table affordable inside a search that changes one square at a time.
 *
 * <h2>Why the seed is fixed</h2>
 *
 * <p>Random keys drawn fresh each run would still work perfectly within one process, and
 * would make every persisted artefact this engine produces -- opening books keyed by hash,
 * tablebases, saved transposition tables -- silently invalid on the next run. A book built
 * yesterday would simply never match a position today, with no error anywhere. So the seed
 * is a constant and the keys are part of the file format.
 */
public final class Zobrist {

    /** A distinctive constant, so a file written with different keys is recognisably foreign. */
    public static final long SEED = 0x5A9C_2B17_C0FF_EE01L;

    private final long[][] pieceSquare;
    private final long[] extra;
    private final long sideToMove;

    /**
     * @param pieces  how many distinct piece kinds exist, counting each colour separately
     * @param squares how many squares the board has
     * @param extras  how many additional state keys are needed (castling rights, en passant
     *                files, ko points -- anything that is part of the position but not a
     *                piece on a square)
     */
    public Zobrist(int pieces, int squares, int extras) {
        Random random = new Random(SEED);
        this.pieceSquare = new long[pieces][squares];
        for (int piece = 0; piece < pieces; piece++) {
            for (int square = 0; square < squares; square++) {
                pieceSquare[piece][square] = random.nextLong();
            }
        }
        this.extra = new long[Math.max(extras, 1)];
        for (int i = 0; i < extra.length; i++) {
            extra[i] = random.nextLong();
        }
        this.sideToMove = random.nextLong();
    }

    public long piece(int piece, int square) {
        return pieceSquare[piece][square];
    }

    public long extra(int index) {
        return extra[index];
    }

    /**
     * The side-to-move key, XORed in when it is the second player's turn.
     *
     * <p>Omitting this is the classic Zobrist bug: the table then answers a question the
     * caller did not ask, handing one player's stored score to the other.
     */
    public long side() {
        return sideToMove;
    }

    public int extraCount() {
        return extra.length;
    }
}
