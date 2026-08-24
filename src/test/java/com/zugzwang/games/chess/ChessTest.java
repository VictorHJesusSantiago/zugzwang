package com.zugzwang.games.chess;

import com.zugzwang.core.Game;
import com.zugzwang.core.GameContract;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChessTest extends GameContract<ChessMove> {

    @Override
    protected Game<ChessMove> newGame() {
        return new Chess();
    }

    @Override
    protected int playouts() {
        return 8;
    }

    @Nested
    @DisplayName("castling")
    class Castling {

        @Test
        @DisplayName("both castles are available when nothing is in the way")
        void castlingIsGenerated() {
            Chess game = new Chess("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
            List<String> castles = game.legalMoves().stream()
                    .filter(ChessMove::isCastle).map(game::describe).sorted().toList();

            assertEquals(List.of("O-O", "O-O-O"), castles);
        }

        @Test
        @DisplayName("the king may not castle out of check")
        void notOutOfCheck() {
            Chess game = new Chess("r3k2r/8/8/8/8/8/4r3/R3K2R w KQ - 0 1");
            assertTrue(game.inCheck());
            assertTrue(game.legalMoves().stream().noneMatch(ChessMove::isCastle),
                    "castling is not a way to escape check");
        }

        @Test
        @DisplayName("the king may not castle through an attacked square")
        void notThroughCheck() {
            // A black rook on f8 covers f1, the square the king crosses on the way to g1.
            // The king's destination is perfectly safe, so a check that looks only at where
            // the king lands would allow this.
            Chess game = new Chess("r4rk1/8/8/8/8/8/8/R3K2R w KQ - 0 1");

            List<String> castles = game.legalMoves().stream()
                    .filter(ChessMove::isCastle).map(game::describe).toList();
            assertEquals(List.of("O-O-O"), castles,
                    "kingside is illegal because f1 is attacked; queenside is fine");
        }

        @Test
        @DisplayName("the king may not castle into check")
        void notIntoCheck() {
            Chess game = new Chess("r5rk/8/8/8/8/8/8/R3K2R w KQ - 0 1");
            assertTrue(game.legalMoves().stream()
                            .noneMatch(move -> move.kind() == ChessMove.Kind.CASTLE_KINGSIDE),
                    "g1 is attacked, so O-O is illegal");
        }

        @Test
        @DisplayName("queenside castling is legal even when b1 is attacked")
        void theRookMayPassThroughFire() {
            // b1 is attacked but the king never stands there -- only the rook crosses it,
            // and rooks are allowed to be attacked. Rejecting this is a common over-correction.
            Chess game = new Chess("1r2k3/8/8/8/8/8/8/R3K3 w Q - 0 1");
            assertTrue(game.legalMoves().stream()
                            .anyMatch(move -> move.kind() == ChessMove.Kind.CASTLE_QUEENSIDE),
                    "the rook may pass through an attacked square:\n" + game.render());
        }

        @Test
        @DisplayName("moving the king gives up both rights")
        void theKingMovingCosts() {
            Chess game = new Chess("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
            game.play(game.parse("Kf1"));
            game.play(game.parse("Ke7"));
            game.play(game.parse("Ke1"));
            game.play(game.parse("Ke8"));

            assertEquals(0, game.castlingRights() & (Chess.WHITE_KINGSIDE | Chess.WHITE_QUEENSIDE),
                    "the king went back home, but the right is gone for good");
            assertTrue(game.legalMoves().stream().noneMatch(ChessMove::isCastle));
        }

        @Test
        @DisplayName("capturing a rook on its home square removes the right")
        void capturingTheRookCosts() {
            // The case that is nearly always missing. The rook does not move -- it is taken.
            // Without this, the engine offers a castle with a piece that is not there.
            Chess game = new Chess("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
            Chess afterCapture = new Chess("r3k2R/8/8/8/8/8/8/R3K3 b Qq - 0 1");

            assertEquals(0, afterCapture.castlingRights() & Chess.BLACK_KINGSIDE);
            assertTrue(afterCapture.legalMoves().stream()
                            .noneMatch(move -> move.kind() == ChessMove.Kind.CASTLE_KINGSIDE),
                    "black's h8 rook has been captured, so O-O is impossible");

            // And by playing the capture rather than asserting a FEN, so the rights update
            // itself is what is under test.
            Chess played = new Chess("r3k2r/7R/8/8/8/8/8/R3K3 w Qkq - 0 1");
            played.play(played.parse("Rxh8+"));
            assertEquals(0, played.castlingRights() & Chess.BLACK_KINGSIDE,
                    "capturing on h8 must remove black's kingside right");
        }

        @Test
        @DisplayName("castling moves the rook too")
        void theRookMovesAsWell() {
            Chess game = new Chess("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
            game.play(game.parse("O-O"));

            assertEquals(Chess.KING, Chess.type(game.pieceAt(6)), "the king is on g1");
            assertEquals(Chess.ROOK, Chess.type(game.pieceAt(5)), "the rook is on f1");
            assertEquals(Chess.EMPTY, game.pieceAt(4));
            assertEquals(Chess.EMPTY, game.pieceAt(7));

            game.undo();
            assertEquals(Chess.KING, Chess.type(game.pieceAt(4)), "and back again");
            assertEquals(Chess.ROOK, Chess.type(game.pieceAt(7)));
        }
    }

    @Nested
    @DisplayName("en passant")
    class EnPassant {

        @Test
        @DisplayName("a double push creates the capture, for one move only")
        void theWindowIsOneMove() {
            Chess game = new Chess("4k3/8/8/8/5p2/8/4P3/4K3 w - - 0 1");
            game.play(game.parse("e4"));

            assertEquals(20, game.enPassantSquare(), "e3 is the square behind the pawn");
            ChessMove capture = game.parse("fxe3");
            assertNotNull(capture, "black may take en passant immediately");

            // Let the moment pass instead.
            game.play(game.parse("Kd8"));
            game.play(game.parse("Kd2"));
            assertEquals(-1, game.enPassantSquare());
            assertNull(game.parse("fxe3"), "the chance is gone");
        }

        @Test
        @DisplayName("the captured pawn is not on the square the capturer lands on")
        void theVictimIsElsewhere() {
            Chess game = new Chess("4k3/8/8/8/5p2/8/4P3/4K3 w - - 0 1");
            game.play(game.parse("e4"));
            game.play(game.parse("fxe3"));

            assertEquals(Chess.EMPTY, game.pieceAt(28), "e4, where the white pawn stood");
            assertEquals(Chess.PAWN, Chess.type(game.pieceAt(20)), "the black pawn is on e3");

            game.undo();
            assertEquals(Chess.PAWN, Chess.type(game.pieceAt(28)),
                    "undoing must put the pawn back on e4, not on e3");
        }

        @Test
        @DisplayName("an en passant capture that would expose the king is illegal")
        void itCanBePinned() {
            // The only move in chess that empties two squares on one rank at once, which is
            // how a king on the same rank as a rook can be exposed by it. Nothing in ordinary
            // pin detection covers this; playing the move and looking does.
            Chess game = new Chess("8/8/8/K2pP2r/8/8/8/7k w - d6 0 1");

            assertTrue(game.legalMoves().stream()
                            .noneMatch(move -> move.kind() == ChessMove.Kind.EN_PASSANT),
                    "exd6 empties both d5 and e5, opening the rook's line to the king:\n"
                            + game.render());
        }
    }

    @Nested
    @DisplayName("promotion")
    class Promotion {

        @Test
        @DisplayName("a pawn reaching the last rank has four moves, not one")
        void allFourPieces() {
            Chess game = new Chess("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
            List<String> promotions = game.legalMoves().stream()
                    .filter(ChessMove::isPromotion).map(game::describe).sorted().toList();

            assertEquals(List.of("a8=B", "a8=N", "a8=Q+", "a8=R+"), promotions,
                    "a queen or a rook on a8 checks the king along the eighth rank; a bishop "
                            + "or a knight does not, and the notation records the difference");
        }

        @Test
        @DisplayName("the promoted piece appears, and undo restores a pawn")
        void thePieceChanges() {
            Chess game = new Chess("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
            game.play(game.parse("a8=N"));

            assertEquals(Chess.KNIGHT, Chess.type(game.pieceAt(56)));

            game.undo();
            assertEquals(Chess.PAWN, Chess.type(game.pieceAt(48)),
                    "taking back a promotion must restore a pawn, not leave a knight");
        }

        @Test
        @DisplayName("under-promotion to a knight can be the only winning move")
        void knightPromotionMatters() {
            // Promoting to a queen here is stalemate. Promoting to a knight is check, and
            // wins. An engine that generates only queen promotions cannot find this.
            // White king h5, pawn f7, black king h7. Promoting to a queen covers g7, g8
            // and h8 while the white king covers g6 and h6 -- the black king is left with
            // nothing, and is not in check, which is stalemate. A knight on f8 checks h7
            // instead, and the game goes on.
            //
            // The two blocked pawns on the a-file are not decoration. Without them, white
            // ends up with king and knight against a bare king after f8=N, which is drawn
            // by insufficient material -- so the promotion that was supposed to save the
            // game ends it just the same, for an entirely different reason.
            Chess game = new Chess("8/5P1k/8/7K/8/p7/P7/8 w - - 0 1");

            ChessMove queen = game.parse("f8=Q");
            ChessMove knight = game.parse("f8=N");
            assertNotNull(queen);
            assertNotNull(knight);

            game.play(queen);
            assertTrue(game.outcome().isDraw(), "f8=Q is stalemate: " + game.outcome());
            game.undo();

            game.play(knight);
            assertFalse(game.isTerminal(), "f8=N checks and the game goes on");
            game.undo();
        }
    }

    @Nested
    @DisplayName("how games end")
    class Endings {

        @Test
        @DisplayName("the shortest checkmate")
        void foolsMate() {
            Chess game = new Chess();
            for (String move : new String[] {"f3", "e5", "g4", "Qh4#"}) {
                ChessMove parsed = game.parse(move);
                assertNotNull(parsed, "could not parse " + move);
                game.play(parsed);
            }

            Outcome outcome = game.outcome();
            assertEquals(Player.SECOND, outcome.winner());
            assertEquals("checkmate", outcome.reason());
            assertTrue(game.legalMoves().isEmpty());
        }

        @Test
        @DisplayName("stalemate is a draw, not a loss")
        void stalemate() {
            Chess game = new Chess("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1");

            assertFalse(game.inCheck(), "the king is not attacked");
            assertTrue(game.legalMoves().isEmpty(), "and has nowhere to go");
            assertTrue(game.outcome().isDraw());
            assertEquals(0.5, game.outcome().score(Player.FIRST));
        }

        @Test
        @DisplayName("fifty moves without a pawn move or a capture is a draw")
        void theFiftyMoveRule() {
            Chess game = new Chess("4k3/8/8/8/8/8/8/R3K3 w - - 99 60");
            assertFalse(game.isTerminal(), "ninety-nine half-moves is not yet a draw");

            game.play(game.parse("Ra2"));
            assertTrue(game.outcome().isDraw(), "the hundredth is: " + game.outcome());
            assertEquals("fifty-move rule", game.outcome().reason());
        }

        @Test
        @DisplayName("the same position three times is a draw")
        void threefoldRepetition() {
            Chess game = new Chess("4k3/8/8/8/8/8/8/R3K2R w KQ - 0 1");

            // Shuffling rooks and kings back and forth. The cycle is four plies long, so
            // the first repetition of a position comes after eight and the third occurrence
            // -- which is what the rule actually requires -- only after twelve. Castling
            // rights fall away on the very first move, which makes the position before it
            // different from every position after it, and that is exactly why the rights
            // belong in the hash.
            String[] shuffle = {"Rh2", "Ke7", "Rh1", "Ke8"};
            int played = 0;

            for (int cycle = 0; cycle < 4 && !game.isTerminal(); cycle++) {
                for (String move : shuffle) {
                    if (game.isTerminal()) {
                        break;
                    }
                    game.play(game.parse(move));
                    played++;
                }
            }

            assertTrue(game.outcome().isDraw(),
                    "the position has occurred three times: " + game.outcome());
            assertTrue(played > 8,
                    "a draw before the twelfth ply means positions are being counted that "
                            + "are not actually identical; it stopped after " + played);
        }

        @Test
        @DisplayName("king and bishop against king cannot mate")
        void insufficientMaterial() {
            assertTrue(new Chess("4k3/8/8/8/8/8/8/4K3 w - - 0 1").outcome().isDraw());
            assertTrue(new Chess("4k3/8/8/8/8/8/8/2B1K3 w - - 0 1").outcome().isDraw());
            assertTrue(new Chess("4k3/8/8/8/8/8/8/2N1K3 w - - 0 1").outcome().isDraw());

            assertFalse(new Chess("4k3/8/8/8/8/8/7P/4K3 w - - 0 1").outcome().isDraw(),
                    "a pawn can promote, so it is never insufficient");
            assertFalse(new Chess("4k3/8/8/8/8/8/8/2R1K3 w - - 0 1").outcome().isDraw(),
                    "a rook mates");
        }

        @Test
        @DisplayName("a dead position is drawn even when the king is in check")
        void insufficientMaterialOutranksCheck() {
            // Deliberate, and it is worth being explicit about why it is safe. The material
            // combinations declared drawn here -- bare kings, king and one minor, and two
            // bishops of one colour -- are all combinations in which checkmate cannot be
            // constructed at all, so testing for the draw first can never hide a mate. It
            // does mean a position can be simultaneously "in check" and over, which looks
            // wrong until you notice the check cannot be converted into anything.
            Chess game = new Chess("7k/8/8/8/8/8/6N1/6K1 b - - 0 1");
            assertTrue(game.outcome().isDraw(), "king and knight against a bare king");
            assertEquals("insufficient material", game.outcome().reason());
        }

        @Test
        @DisplayName("bishops on the same colour cannot mate; on opposite colours the rule stops")
        void bishopsOfOneColour() {
            assertTrue(new Chess("4k3/8/8/8/8/b7/8/2B1K3 w - - 0 1").outcome().isDraw(),
                    "c1 and a3 are both dark squares, so between them they cover half the "
                            + "board and can never mate");
            assertFalse(new Chess("4k3/8/8/8/b7/8/8/2B1K3 w - - 0 1").outcome().isDraw(),
                    "a4 is light and c1 is dark, so the position is not automatically drawn");
        }
    }

    @Nested
    @DisplayName("notation")
    class Notation {

        @Test
        @DisplayName("FEN survives a round trip")
        void fenRoundTrips() {
            String[] positions = {
                Chess.START_FEN,
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1",
                "4k3/8/8/8/5pP1/8/8/4K3 b - g3 0 42",
            };
            for (String fen : positions) {
                assertEquals(fen, new Chess(fen).fen());
            }
        }

        @Test
        @DisplayName("algebraic notation disambiguates by file, then rank, then both")
        void sanDisambiguation() {
            // The king has to stand somewhere other than between the two rooks, or the
            // second rook cannot reach the square and there is nothing to disambiguate.
            Chess byFile = new Chess("4k3/8/8/8/4K3/8/8/R6R w - - 0 1");
            assertEquals("Rab1", byFile.san(byFile.parse("a1b1")),
                    "two rooks on the first rank are told apart by their file");

            Chess byRank = new Chess("R7/4k3/8/8/8/8/8/R3K3 w - - 0 1");
            assertEquals("R1a5", byRank.san(byRank.parse("a1a5")),
                    "two rooks on the a-file share a file, so the rank distinguishes them");

            // Three queens bearing on f3: d1 shares its file with d5 and its rank with h1,
            // so neither coordinate identifies it alone. This is the case implementations
            // forget, and it needs a position where it genuinely arises.
            Chess byBoth = new Chess("4k3/8/8/3Q4/8/K7/8/3Q3Q w - - 0 1");
            assertEquals("Qd1f3", byBoth.san(byBoth.parse("d1f3")),
                    "neither the file nor the rank is enough on its own");
        }

        @Test
        @DisplayName("check and mate are marked")
        void checkMarkers() {
            Chess check = new Chess("4k3/8/8/8/8/8/8/R3K3 w - - 0 1");
            assertEquals("Ra8+", check.san(check.parse("a1a8")));

            Chess mate = new Chess("4k3/6R1/8/8/8/8/8/R3K3 w - - 0 1");
            assertEquals("Ra8#", mate.san(mate.parse("a1a8")),
                    "the rook on g7 covers d7, e7 and f7, so the king has nowhere to go");
        }

        @Test
        @DisplayName("castling and promotion are written the usual way")
        void specialNotation() {
            Chess castle = new Chess("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1");
            assertEquals("O-O", castle.san(castle.parse("e1g1")));
            assertEquals("O-O-O", castle.san(castle.parse("e1c1")));

            Chess promote = new Chess("1n2k3/P7/8/8/8/8/8/4K3 w - - 0 1");
            assertEquals("a8=Q", promote.san(promote.parse("a7a8q")),
                    "the black knight on b8 blocks the rank, so this is not check");
            assertEquals("axb8=N", promote.san(promote.parse("a7b8n")));
        }

        @Test
        @DisplayName("both notations parse, with or without the check marker")
        void parsingIsForgiving() {
            Chess game = new Chess("4k3/8/8/8/8/8/8/R3K3 w - - 0 1");
            ChessMove expected = game.parse("a1a8");

            assertEquals(expected, game.parse("Ra8+"));
            assertEquals(expected, game.parse("Ra8"));
            assertEquals(expected, game.parse("a1a8"));
            assertNull(game.parse("Rb9"));
        }
    }

    @Nested
    @DisplayName("evaluation")
    class Evaluation {

        @Test
        @DisplayName("material dominates")
        void aQueenIsWorthMoreThanAPawn() {
            Chess withQueen = new Chess("4k3/8/8/8/8/8/8/3QK3 w - - 0 1");
            assertTrue(withQueen.evaluate() > 800,
                    "a whole queen up should evaluate near nine pawns, not " + withQueen.evaluate());
        }

        @Test
        @DisplayName("the sign follows the side to move")
        void theSignIsRelative() {
            String fen = "4k3/8/8/8/8/8/8/3QK3";
            int forWhite = new Chess(fen + " w - - 0 1").evaluate();
            int forBlack = new Chess(fen + " b - - 0 1").evaluate();

            assertEquals(forWhite, -forBlack,
                    "the same position read from both sides must be exactly opposite");
        }

        @Test
        @DisplayName("the king wants shelter early and the centre late")
        void theKingChangesJobs() {
            // Same king square, wildly different amounts of material. With queens on, g1 is
            // where the king belongs; in a bare endgame it is a wasted piece there.
            Chess middlegame = new Chess("rnbq1rk1/pppppppp/8/8/8/8/PPPPPPPP/RNBQ1RK1 w - - 0 1");
            Chess endgame = new Chess("6k1/8/8/8/8/8/8/6K1 w - - 0 1");

            Chess centralised = new Chess("6k1/8/8/4K3/8/8/8/8 w - - 0 1");
            assertTrue(centralised.evaluate() > endgame.evaluate(),
                    "in an empty endgame a centralised king is worth more than one in the "
                            + "corner: " + centralised.evaluate() + " vs " + endgame.evaluate());
            assertEquals(0, middlegame.evaluate(),
                    "a symmetric middlegame is balanced whatever the king tables say");
        }

        @Test
        @DisplayName("a passed pawn is worth more the further it has gone")
        void passedPawnsAccelerate() {
            Chess near = new Chess("4k3/8/8/8/8/8/8/4K3 w - - 0 1");
            Chess onSeventh = new Chess("4k3/P7/8/8/8/8/8/4K3 w - - 0 1");
            Chess onSecond = new Chess("4k3/8/8/8/8/8/P7/4K3 w - - 0 1");

            assertTrue(onSeventh.evaluate() > onSecond.evaluate(),
                    "a pawn one square from queening beats one on its starting square: "
                            + onSeventh.evaluate() + " vs " + onSecond.evaluate());
            assertTrue(onSecond.evaluate() > near.evaluate(), "and any pawn beats no pawn");
        }

        @Test
        @DisplayName("doubled and isolated pawns are penalised")
        void pawnStructureCounts() {
            Chess healthy = new Chess("4k3/8/8/8/8/8/PP6/4K3 w - - 0 1");
            Chess doubled = new Chess("4k3/8/8/8/8/P7/P7/4K3 w - - 0 1");

            assertTrue(healthy.evaluate() > doubled.evaluate(),
                    "two pawns side by side are worth more than two on the same file: "
                            + healthy.evaluate() + " vs " + doubled.evaluate());
        }
    }

    @Nested
    @DisplayName("the tactical interface")
    class Tactics {

        @Test
        @DisplayName("noisy moves are captures and promotions, and nothing else")
        void noisyMovesAreNoisy() {
            Chess game = new Chess("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1");

            List<ChessMove> noisy = game.noisyMoves();
            List<ChessMove> all = game.legalMoves();

            assertFalse(noisy.isEmpty());
            assertTrue(all.containsAll(noisy), "every noisy move must be legal");
            for (ChessMove move : noisy) {
                assertTrue(move.isCapture() || move.isPromotion(),
                        game.describe(move) + " is quiet and should not be in the noisy list");
            }
            for (ChessMove move : all) {
                if (move.isCapture() || move.isPromotion()) {
                    assertTrue(noisy.contains(move),
                            game.describe(move) + " is noisy and is missing from the list");
                }
            }
        }

        @Test
        @DisplayName("being in check is reported as forced")
        void checkIsForcing() {
            assertTrue(new Chess("4k3/8/8/8/8/8/8/4R1K1 b - - 0 1").forced(),
                    "the rook on e1 stares straight up the e-file at the king");
            assertFalse(new Chess("4k3/8/8/8/8/8/8/R2K4 w - - 0 1").forced(),
                    "a rook on a1 attacks neither the rank nor the file the king is on");
        }

        @Test
        @DisplayName("a null move is refused in check and in a pawn endgame")
        void nullMoveSafety() {
            assertFalse(new Chess("4k3/8/8/8/8/8/8/R2K4 b - - 0 1").nullMoveSafe(),
                    "passing while in check proves nothing at all");
            assertFalse(new Chess("4k3/8/4p3/8/8/4P3/8/4K3 w - - 0 1").nullMoveSafe(),
                    "king and pawn endgames are exactly where zugzwang lives");
            assertTrue(new Chess("4k3/8/8/8/8/8/8/R3K3 w - - 0 1").nullMoveSafe(),
                    "with a rook on the board the assumption is reasonable");
        }

        @Test
        @DisplayName("a null move passes the turn and takes it back cleanly")
        void nullMoveIsReversible() {
            Chess game = new Chess("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1");
            long before = game.hash();
            String board = game.render();

            game.playNull();
            assertEquals(Player.SECOND, game.sideToMove());

            game.undoNull();
            assertEquals(before, game.hash(), "the hash must come back exactly");
            assertEquals(board, game.render());
        }

        @Test
        @DisplayName("capture ordering puts the small piece taking the big one first")
        void mostValuableVictimLeastValuableAttacker() {
            Chess game = new Chess("4k3/8/8/3q4/4P3/8/8/3QK3 w - - 0 1");

            ChessMove pawnTakesQueen = game.parse("exd5");
            assertNotNull(pawnTakesQueen);
            ChessMove queenTakesQueen = game.parse("Qxd5");
            assertNotNull(queenTakesQueen);

            assertTrue(game.orderingHint(pawnTakesQueen) > game.orderingHint(queenTakesQueen),
                    "a pawn taking a queen is nearly always good and should be looked at "
                            + "before a queen taking a queen, which usually needs proving");
        }
    }
}
