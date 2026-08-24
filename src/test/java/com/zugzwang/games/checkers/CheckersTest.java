package com.zugzwang.games.checkers;

import com.zugzwang.core.Game;
import com.zugzwang.core.GameContract;
import com.zugzwang.core.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CheckersTest extends GameContract<CheckersMove> {

    @Override
    protected Game<CheckersMove> newGame() {
        return new Checkers();
    }

    @Override
    protected int playouts() {
        return 20;
    }

    @Nested
    @DisplayName("move generation, counted exhaustively")
    class Perft {

        /**
         * Published node counts for English draughts from the opening position.
         *
         * <p>Every rule in the game is folded into these numbers. Forget that captures are
         * compulsory and depth 3 is far too large; treat a double jump as two moves and the
         * parity of the whole tree changes; let a crowned man carry on jumping and the counts
         * drift from depth 7 onwards, where the first promotions appear. One number per depth
         * covers all of it.
         */
        @Test
        @DisplayName("the tree is exactly the size it is known to be")
        void perftMatchesPublishedCounts() {
            long[] expected = {1, 7, 49, 302, 1469, 7361, 36768, 179740, 845931};

            Checkers game = new Checkers();
            for (int depth = 1; depth < expected.length; depth++) {
                assertEquals(expected[depth], perft(game, depth),
                        "perft(" + depth + ") is wrong, so the move generator is wrong");
            }
        }

        private long perft(Game<CheckersMove> game, int depth) {
            if (depth == 0) {
                return 1;
            }
            List<CheckersMove> moves = game.legalMoves();
            if (moves.isEmpty()) {
                return 1;
            }
            if (depth == 1) {
                return moves.size();
            }
            long total = 0;
            for (CheckersMove move : moves) {
                game.play(move);
                total += perft(game, depth - 1);
                game.undo();
            }
            return total;
        }
    }

    @Nested
    @DisplayName("the rules")
    class Rules {

        @Test
        @DisplayName("the opening position is set up the way the numbering says")
        void theOpeningPosition() {
            Checkers game = new Checkers();

            assertEquals(12, game.pieces(Player.FIRST));
            assertEquals(12, game.pieces(Player.SECOND));
            assertEquals('b', game.pieceAt(1), "squares 1 to 12 are black");
            assertEquals('b', game.pieceAt(12));
            assertEquals('.', game.pieceAt(13), "the middle two rows start empty");
            assertEquals('.', game.pieceAt(20));
            assertEquals('w', game.pieceAt(21), "squares 21 to 32 are white");
            assertEquals('w', game.pieceAt(32));

            assertEquals(7, game.legalMoves().size(), "seven opening moves, as the books have it");
        }

        @Test
        @DisplayName("a man moves forward and never back")
        void menOnlyGoForward() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'b');
            game.setSideToMove(Player.FIRST);

            List<String> moves = game.legalMoves().stream().map(game::describe).sorted().toList();
            assertEquals(List.of("15-18", "15-19"), moves,
                    "black moves down the board; 15-10 and 15-11 are backwards and illegal");
        }

        @Test
        @DisplayName("a king moves in all four directions")
        void kingsGoBothWays() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'B');
            game.setSideToMove(Player.FIRST);

            assertEquals(4, game.legalMoves().size(),
                    "a king in the middle of an empty board has four moves");
        }

        @Test
        @DisplayName("if a capture exists, nothing else is legal")
        void captureIsCompulsory() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'b');
            game.place(19, 'w');
            game.place(12, 'b');      // has a quiet move available, which must be suppressed
            game.setSideToMove(Player.FIRST);

            List<CheckersMove> moves = game.legalMoves();
            assertEquals(1, moves.size(), "the jump is the only legal move: " + moves);
            assertTrue(moves.get(0).isCapture());
            assertEquals("15x24", game.describe(moves.get(0)));
        }

        @Test
        @DisplayName("a double jump is one move, not two")
        void multipleJumpsAreASingleMove() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'b');
            game.place(19, 'w');
            game.place(27, 'w');
            game.setSideToMove(Player.FIRST);

            List<CheckersMove> moves = game.legalMoves();
            assertEquals(1, moves.size());

            CheckersMove jump = moves.get(0);
            assertEquals(2, jump.captured().size(), "both white pieces are taken");
            assertEquals("15x24x31", game.describe(jump));

            game.play(jump);
            assertEquals(Player.SECOND, game.sideToMove(),
                    "the opponent does not get a turn in the middle of a sequence");
            assertEquals(0, game.pieces(Player.SECOND), "both jumped pieces are gone");
        }

        @Test
        @DisplayName("a sequence that can continue must continue")
        void jumpsCannotBeAbandonedHalfway() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'b');
            game.place(19, 'w');
            game.place(27, 'w');
            game.setSideToMove(Player.FIRST);

            for (CheckersMove move : game.legalMoves()) {
                assertFalse(move.captured().size() == 1,
                        "stopping after one jump is not a legal move: " + game.describe(move));
            }
        }

        @Test
        @DisplayName("a man that reaches the far rank is crowned")
        void crowning() {
            Checkers game = new Checkers();
            game.clear();
            game.place(28, 'b');
            game.setSideToMove(Player.FIRST);

            CheckersMove move = game.parse("28-32");
            assertNotNull(move);
            game.play(move);

            assertEquals('B', game.pieceAt(32), "reaching the last row makes a king");
        }

        @Test
        @DisplayName("crowning ends the move, even with another jump available")
        void crowningStopsAJumpSequence() {
            // This is the English rule and the opposite of the international one. Black's man
            // jumps onto the last rank and is crowned; the further jump a king could make
            // from there is not part of this move.
            Checkers game = new Checkers();
            game.clear();
            game.place(23, 'b');
            game.place(27, 'w');
            game.place(25, 'w');
            game.setSideToMove(Player.FIRST);

            List<CheckersMove> moves = game.legalMoves();
            assertEquals(1, moves.size(), "one jump, onto the crowning square: " + moves);

            CheckersMove jump = moves.get(0);
            assertEquals(1, jump.captured().size(),
                    "the sequence stops at the crowning; " + game.describe(jump)
                            + " continues past it");
            assertEquals(32, jump.to());

            game.play(jump);
            assertEquals('B', game.pieceAt(32));
        }

        @Test
        @DisplayName("a player with no move loses, pieces or not")
        void beingStuckIsLosing() {
            Checkers game = new Checkers();
            game.clear();
            game.place(32, 'b');
            game.place(28, 'w');
            game.place(27, 'w');
            game.setSideToMove(Player.FIRST);

            assertTrue(game.legalMoves().isEmpty(),
                    "black is on the edge with both escape squares occupied:\n" + game.render());
            assertEquals(Player.SECOND, game.outcome().winner(),
                    "having no move loses, even with a piece still on the board");
        }

        @Test
        @DisplayName("losing every piece loses the game")
        void runningOutOfPiecesIsLosing() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'w');
            game.setSideToMove(Player.FIRST);

            assertEquals(Player.SECOND, game.outcome().winner());
        }

        @Test
        @DisplayName("kings shuffling forever is a draw, not a game")
        void inactivityIsADraw() {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, 'B');
            game.place(20, 'W');
            game.setSideToMove(Player.FIRST);

            java.util.Random random = new java.util.Random(4);
            int plies = 0;
            while (!game.isTerminal() && plies < 300) {
                List<CheckersMove> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
                plies++;
            }

            assertTrue(game.isTerminal(),
                    "two kings on an open board cannot force anything, so the game has to be "
                            + "declared drawn or a Monte Carlo playout never returns");
            assertTrue(game.outcome().isDraw(), "and drawn, not won: " + game.outcome());
        }
    }

    @Nested
    @DisplayName("evaluation")
    class Evaluation {

        @Test
        @DisplayName("a king is worth more than a man but less than two")
        void kingsAreWorthAboutOneAndThreeQuarters() {
            assertTrue(valueOf('B') > valueOf('b'));
            assertTrue(valueOf('B') < 2 * valueOf('b'),
                    "three men against two kings is not a lost position, so a king cannot be "
                            + "worth two men");
        }

        private int valueOf(char piece) {
            Checkers game = new Checkers();
            game.clear();
            game.place(15, piece);
            game.setSideToMove(Player.FIRST);
            return game.evaluate();
        }

        @Test
        @DisplayName("an advanced man is worth more than one at home")
        void advancementCounts() {
            Checkers advanced = new Checkers();
            advanced.clear();
            advanced.place(28, 'b');
            advanced.setSideToMove(Player.FIRST);

            Checkers home = new Checkers();
            home.clear();
            home.place(4, 'b');
            home.setSideToMove(Player.FIRST);

            assertTrue(advanced.evaluate() > home.evaluate(),
                    "a man one square from crowning must beat one on the back rank: "
                            + advanced.evaluate() + " vs " + home.evaluate());
        }
    }
}
