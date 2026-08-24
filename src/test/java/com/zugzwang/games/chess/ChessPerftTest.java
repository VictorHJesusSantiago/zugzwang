package com.zugzwang.games.chess;

import com.zugzwang.core.Game;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Perft: the only chess move generator test that is worth anything.
 *
 * <p>It counts the leaves of the move tree at a fixed depth and compares against published
 * totals. Every rule is folded into a single number, so there is nowhere for a mistake to
 * hide -- a castling right that survives a rook capture, an en passant square set one move
 * too late, a promotion that only ever makes queens, a pinned piece allowed to move: all of
 * them change the count.
 *
 * <p>The positions below are not arbitrary. They are the standard set the chess programming
 * community converged on precisely because each of them breaks a different plausible
 * implementation. The third is a rook and pawn endgame full of discovered checks and en
 * passant subtleties; the fourth is a mirror-image position bristling with promotions; the
 * fifth was constructed to catch engines that mishandle castling rights.
 */
class ChessPerftTest {

    @Test
    @DisplayName("the opening position")
    void startingPosition() {
        check(Chess.START_FEN, 20, 400, 8902, 197281, 4865609);
    }

    @Test
    @DisplayName("Kiwipete: castling, pins and every kind of capture at once")
    void kiwipete() {
        check("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                48, 2039, 97862, 4085603);
    }

    @Test
    @DisplayName("a rook endgame full of discovered checks and en passant")
    void positionThree() {
        check("8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                14, 191, 2812, 43238, 674624);
    }

    @Test
    @DisplayName("promotions, including the under-promotions")
    void positionFour() {
        check("r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1",
                6, 264, 9467, 422333);
    }

    @Test
    @DisplayName("a position built to catch castling-rights bugs")
    void positionFive() {
        check("rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8",
                44, 1486, 62379, 2103487);
    }

    @Test
    @DisplayName("a quiet middlegame, where nothing unusual should happen")
    void positionSix() {
        check("r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10",
                46, 2079, 89890, 3894594);
    }

    @Test
    @DisplayName("the same counts come out after playing and taking back a move")
    void perftIsStableAcrossUndo() {
        // Perft is computed with make and unmake at every node, so a perft that is right is
        // already strong evidence that undo restores the position. This makes the claim
        // directly: play every first move, take it back, and count again.
        Chess game = new Chess(Chess.START_FEN);
        long before = perft(game, 3);

        for (ChessMove move : game.legalMoves()) {
            game.play(move);
            game.undo();
        }

        assertEquals(before, perft(game, 3),
                "the tree changed size after a move was played and taken back");
    }

    private void check(String fen, long... expected) {
        Chess game = new Chess(fen);
        for (int depth = 1; depth <= expected.length; depth++) {
            long counted = perft(game, depth);
            assertEquals(expected[depth - 1], counted,
                    "perft(" + depth + ") on\n" + game.render()
                            + "expected " + expected[depth - 1] + " but counted " + counted);
        }
    }

    static long perft(Game<ChessMove> game, int depth) {
        if (depth == 0) {
            return 1;
        }
        List<ChessMove> moves = game.legalMoves();
        if (depth == 1) {
            return moves.size();
        }
        long total = 0;
        for (ChessMove move : moves) {
            game.play(move);
            total += perft(game, depth - 1);
            game.undo();
        }
        return total;
    }
}
