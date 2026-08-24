package com.zugzwang.tablebase;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.chess.Chess;
import com.zugzwang.games.chess.ChessMove;
import com.zugzwang.games.tictactoe.TicTacToe;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
import com.zugzwang.search.minimax.AlphaBeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TablebaseTest {

    @Nested
    @DisplayName("tic-tac-toe, checked position by position")
    class ExhaustiveCheck {

        /**
         * The whole point of solving a game this small: there is something to compare against.
         *
         * <p>Alpha-beta searching tic-tac-toe to depth nine is exhaustive, so it returns the
         * true game-theoretic value of every position. The tablebase computes the same values
         * by a completely different route -- backwards from the terminal positions, never
         * searching anything. If the two ever disagree, one of them has a bug, and since both
         * claim to be exact, finding out which is not optional.
         */
        @Test
        @DisplayName("every value matches an exhaustive search")
        void theTableAgreesWithSearch() {
            TicTacToeDomain domain = new TicTacToeDomain();
            Tablebase table = new RetrogradeSolver().solve(domain);
            AlphaBeta<Integer> search = new AlphaBeta<>();

            int compared = 0;
            for (int index = 0; index < domain.size(); index++) {
                Game<Integer> game = domain.position(index);
                if (game == null || game.isTerminal()) {
                    continue;
                }

                SearchResult<Integer> result = search.search(game, SearchLimits.depth(9));
                Tablebase.Entry entry = table.probe(domain, game);
                assertNotNull(entry, "every legal position must be in the table");

                byte expected = !result.decisive() ? Tablebase.DRAW
                        : result.score() > 0 ? Tablebase.WIN : Tablebase.LOSS;

                assertEquals(expected, entry.value(),
                        "the tablebase and the search disagree about:\n" + game.render()
                                + "search says " + result.describeScore()
                                + ", the table says " + entry);
                compared++;
            }

            assertTrue(compared > 4000,
                    "only " + compared + " positions were compared, which is far short of the "
                            + "five thousand or so that exist");
        }

        @Test
        @DisplayName("distances match too, not only the results")
        void theDistancesMatch() {
            // A weaker claim than it looks unless the distances agree as well: two tables can
            // both say "won" and disagree entirely about how the win is achieved.
            TicTacToeDomain domain = new TicTacToeDomain();
            Tablebase table = new RetrogradeSolver().solve(domain);
            AlphaBeta<Integer> search = new AlphaBeta<>();

            int checked = 0;
            for (int index = 0; index < domain.size(); index++) {
                Game<Integer> game = domain.position(index);
                if (game == null || game.isTerminal()) {
                    continue;
                }
                SearchResult<Integer> result = search.search(game, SearchLimits.depth(9));
                if (!result.decisive()) {
                    continue;
                }
                Tablebase.Entry entry = table.probe(domain, game);
                assertEquals(result.distanceToEnd(), entry.distance(),
                        "the search finds the end in " + result.distanceToEnd()
                                + " plies, the table says " + entry.distance() + ":\n"
                                + game.render());
                checked++;
            }
            assertTrue(checked > 1000, "only " + checked + " decisive positions were compared");
        }
    }

    @Nested
    @DisplayName("chess endgames")
    class ChessEndgames {

        /**
         * The published maximum distance to mate for king and rook against king is sixteen
         * moves, and for king and queen against king it is ten. Those numbers are not
         * something this implementation can produce by accident: they come out of solving
         * four hundred thousand positions correctly, and a single systematic error anywhere
         * in the induction moves them.
         */
        @Test
        @DisplayName("king and rook mates in at most sixteen moves")
        void rookEndgameMatchesTheKnownResult() {
            Tablebase table = new RetrogradeSolver().solve(ChessEndgameDomain.rook());

            assertEquals(31, table.longestWin(),
                    "the hardest king-and-rook win is mate in sixteen, which is thirty-one "
                            + "plies -- sixteen white moves and fifteen black ones");
        }

        @Test
        @DisplayName("king and queen mates in at most ten moves")
        void queenEndgameMatchesTheKnownResult() {
            Tablebase table = new RetrogradeSolver().solve(ChessEndgameDomain.queen());

            assertEquals(19, table.longestWin(),
                    "the hardest king-and-queen win is mate in ten, or nineteen plies");
        }

        @Test
        @DisplayName("a lone knight cannot mate, from any position at all")
        void knightEndgameIsEntirelyDrawn() {
            Tablebase table = new RetrogradeSolver().solve(new ChessEndgameDomain(Chess.KNIGHT));

            int[] census = table.census();
            assertEquals(0, census[Tablebase.WIN],
                    "king and knight against king cannot be won, so not one position in four "
                            + "hundred thousand should be marked as a win");
            assertEquals(0, census[Tablebase.LOSS]);
            assertTrue(census[Tablebase.DRAW] > 300_000);
        }

        @Test
        @DisplayName("the engine actually delivers the mate it promises")
        void theTableCanPlayTheWinOut() {
            // Checking the distances are internally consistent is one thing. Playing the
            // whole game out against a defender that also has the table -- so it defends as
            // long as the rules allow -- and arriving at checkmate on exactly the promised
            // move is another.
            ChessEndgameDomain domain = ChessEndgameDomain.rook();
            Tablebase table = new RetrogradeSolver().solve(domain);

            int hardest = table.hardestWin();
            Game<ChessMove> game = domain.position(hardest);
            assertNotNull(game);

            int promised = table.distanceAt(hardest);
            assertEquals(31, promised);

            int played = 0;
            while (!game.isTerminal() && played < 100) {
                ChessMove move = RetrogradeSolver.bestMove(table, domain, game);
                assertNotNull(move, "the table should have a move at ply " + played);
                game.play(move);
                played++;
            }

            assertTrue(game.isTerminal(), "the game did not finish:\n" + game.render());
            assertEquals("checkmate", game.outcome().reason(),
                    "a won position must end in mate, not " + game.outcome());
            assertEquals(promised, played,
                    "the table promised mate in " + promised + " plies and took " + played);
        }

        @Test
        @DisplayName("the same endgame is recognised with the colours the other way round")
        void mirroringWorks() {
            // Only one orientation is stored. A position where black holds the rook has to be
            // mirrored before it is looked up, and the value must come back the same, because
            // it is relative to the side to move and mirroring swaps that too.
            ChessEndgameDomain domain = ChessEndgameDomain.rook();
            Tablebase table = new RetrogradeSolver().solve(domain);

            Chess whiteStrong = new Chess("7k/8/8/8/8/8/R7/6K1 w - - 0 1");
            Chess blackStrong = whiteStrong.mirrored();

            assertEquals("6k1/r7/8/8/8/8/8/7K b - - 0 1", blackStrong.fen(),
                    "mirroring turns the board around and swaps every colour, including "
                            + "whose turn it is");

            Tablebase.Entry direct = table.probe(domain, whiteStrong);
            Tablebase.Entry mirrored = table.probe(domain, blackStrong);

            assertNotNull(direct);
            assertNotNull(mirrored);
            assertEquals(direct.value(), mirrored.value());
            assertEquals(direct.distance(), mirrored.distance());
        }

        @Test
        @DisplayName("mirroring twice gives the position back")
        void mirroringIsItsOwnInverse() {
            String[] positions = {
                Chess.START_FEN,
                "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1",
                "4k3/8/8/8/5pP1/8/8/4K3 b - g3 0 42",
            };
            for (String fen : positions) {
                Chess game = new Chess(fen);
                assertEquals(game.fen(), game.mirrored().mirrored().fen(),
                        "mirroring " + fen + " twice did not come back");
            }
        }

        @Test
        @DisplayName("a position with the wrong material is not in the table")
        void foreignPositionsAreRejected() {
            ChessEndgameDomain domain = ChessEndgameDomain.rook();
            Tablebase table = new RetrogradeSolver().solve(domain);

            assertNull(table.probe(domain, new Chess()), "the opening position is not KRK");
            assertNull(table.probe(domain, new Chess("7k/8/8/8/8/8/Q7/6K1 w - - 0 1")),
                    "a queen is not a rook");
            assertNull(table.probe(domain, new Chess("7k/8/8/8/8/8/RR6/6K1 w - - 0 1")),
                    "two rooks is a different endgame");
        }
    }

    @Nested
    @DisplayName("closure")
    class Closure {

        /**
         * A domain that is not closed, so the guard can be seen to fire.
         *
         * <p>King and pawn against king is the classic case: the pawn promotes and the
         * position becomes king and queen against king, which has no index here. Silently
         * treating the escaping position as unreachable would give confident answers about
         * pawn endgames that are simply invented.
         */
        private static final class PawnDomain implements TablebaseDomain<ChessMove> {

            @Override
            public String name() {
                return "KPK";
            }

            @Override
            public int size() {
                return 64 * 64 * 64 * 2;
            }

            @Override
            public Game<ChessMove> position(int index) {
                int side = index & 1;
                int rest = index >> 1;
                int blackKing = rest & 63;
                int pawn = (rest >> 6) & 63;
                int whiteKing = (rest >> 12) & 63;

                if (whiteKing == blackKing || whiteKing == pawn || pawn == blackKing) {
                    return null;
                }
                if (pawn < 8 || pawn >= 56) {
                    return null;      // pawns do not stand on the first or last rank
                }
                int fileGap = Math.abs((whiteKing & 7) - (blackKing & 7));
                int rankGap = Math.abs((whiteKing >> 3) - (blackKing >> 3));
                if (fileGap <= 1 && rankGap <= 1) {
                    return null;
                }

                int[] board = new int[64];
                board[whiteKing] = Chess.KING;
                board[blackKing] = Chess.KING + 6;
                board[pawn] = Chess.PAWN;

                Player toMove = side == 0 ? Player.FIRST : Player.SECOND;
                Chess game = Chess.fromPieces(board, toMove);
                int enemyKing = toMove == Player.FIRST ? blackKing : whiteKing;
                if (game.isAttacked(enemyKing, toMove)) {
                    return null;
                }
                return game;
            }

            @Override
            public int index(Game<ChessMove> game) {
                if (!(game instanceof Chess position)) {
                    return -1;
                }
                int whiteKing = -1;
                int blackKing = -1;
                int pawn = -1;

                for (int square = 0; square < 64; square++) {
                    int piece = position.pieceAt(square);
                    if (piece == Chess.EMPTY) {
                        continue;
                    }
                    if (piece == Chess.KING) {
                        whiteKing = square;
                    } else if (piece == Chess.KING + 6) {
                        blackKing = square;
                    } else if (piece == Chess.PAWN) {
                        pawn = square;
                    } else {
                        return -1;      // a promoted queen, which is what makes this leak
                    }
                }
                if (whiteKing < 0 || blackKing < 0 || pawn < 0) {
                    return -1;
                }
                int side = position.sideToMove() == Player.FIRST ? 0 : 1;
                return (((whiteKing << 6 | pawn) << 6) | blackKing) << 1 | side;
            }
        }

        @Test
        @DisplayName("an unclosed domain is refused, not quietly solved")
        void leakingDomainsAreCaught() {
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                    () -> new RetrogradeSolver().solve(new PawnDomain()));

            assertTrue(failure.getMessage().contains("not closed"),
                    "the message should say what is wrong: " + failure.getMessage());
        }
    }

    @Nested
    @DisplayName("storage")
    class Storage {

        @Test
        @DisplayName("a saved table reloads identically")
        void roundTrip(@TempDir Path directory) throws IOException {
            TicTacToeDomain domain = new TicTacToeDomain();
            Tablebase original = new RetrogradeSolver().solve(domain);

            Path file = directory.resolve("tictactoe.tb");
            original.save(file);
            Tablebase reloaded = Tablebase.load(file);

            assertEquals(original.domainName(), reloaded.domainName());
            assertEquals(original.size(), reloaded.size());
            assertEquals(original.longestWin(), reloaded.longestWin());

            for (int index = 0; index < original.size(); index++) {
                assertEquals(original.valueAt(index), reloaded.valueAt(index),
                        "value differs at index " + index);
                assertEquals(original.distanceAt(index), reloaded.distanceAt(index),
                        "distance differs at index " + index);
            }
        }

        @Test
        @DisplayName("a file that is not a tablebase is refused")
        void badFilesAreRejected(@TempDir Path directory) throws IOException {
            Path file = directory.resolve("nonsense.tb");
            java.nio.file.Files.writeString(file, "this is not a tablebase");

            assertThrows(IOException.class, () -> Tablebase.load(file));
        }
    }
}
