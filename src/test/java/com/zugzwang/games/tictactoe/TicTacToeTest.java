package com.zugzwang.games.tictactoe;

import com.zugzwang.core.Game;
import com.zugzwang.core.GameContract;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TicTacToeTest extends GameContract<Integer> {

    @Override
    protected Game<Integer> newGame() {
        return new TicTacToe();
    }

    @Nested
    @DisplayName("the rules")
    class Rules {

        @Test
        void theOpeningPositionHasNineMoves() {
            assertEquals(9, new TicTacToe().legalMoves().size());
        }

        @Test
        void aRowOfThreeWins() {
            TicTacToe game = play(0, 3, 1, 4, 2);
            Outcome outcome = game.outcome();

            assertTrue(outcome.finished());
            assertEquals(Player.FIRST, outcome.winner());
            assertTrue(game.legalMoves().isEmpty(), "a finished game offers no moves");
        }

        @Test
        void aDiagonalWins() {
            assertEquals(Player.SECOND, play(0, 4, 1, 0 + 2, 8, 6).outcome().winner());
        }

        @Test
        void aFullBoardWithNoLineIsADrawn() {
            // X O X
            // X O O
            // O X X
            TicTacToe game = play(0, 1, 2, 4, 3, 5, 7, 6, 8);
            assertTrue(game.outcome().isDraw());
            assertEquals(0.5, game.outcome().score(Player.FIRST));
        }

        @Test
        void aWinEndsTheGameEvenWithEmptySquares() {
            TicTacToe game = play(0, 3, 1, 4, 2);
            assertTrue(game.remainingPlyBound() > 0, "there are still empty squares");
            assertTrue(game.legalMoves().isEmpty(), "but the game is over, so there are no moves");
        }
    }

    @Nested
    @DisplayName("notation")
    class Notation {

        @Test
        void cornersAreNamedLikeAChessboard() {
            TicTacToe game = new TicTacToe();
            assertEquals("a3", game.describe(0));
            assertEquals("c3", game.describe(2));
            assertEquals("a1", game.describe(6));
            assertEquals("c1", game.describe(8));
        }

        @Test
        void anIllegalOrUnknownMoveParsesToNothing() {
            TicTacToe game = new TicTacToe();
            game.play(4);
            assertNull(game.parse("b2"), "b2 is taken");
            assertNull(game.parse("z9"));
        }
    }

    @Nested
    @DisplayName("evaluation")
    class Evaluation {

        @Test
        void twoInARowIsWorthMoreThanOne() {
            TicTacToe strong = play(0, 8, 1, 7);   // X has a3 and b3, threatening c3
            TicTacToe weak = play(0, 8, 5, 7);     // X has two scattered cells

            // Both are X to move, so both evaluations are from the same point of view.
            assertEquals(Player.FIRST, strong.sideToMove());
            assertEquals(Player.FIRST, weak.sideToMove());
            assertTrue(strong.evaluate() > weak.evaluate(),
                    "an aligned pair should evaluate above a scattered one: "
                            + strong.evaluate() + " vs " + weak.evaluate());
        }

        @Test
        void theSameAdvantageReadsPositiveForOneSideAndNegativeForTheOther() {
            // The interesting comparison -- one position, the other player to move -- is not
            // expressible in this game: the number of pieces on the board fixes whose turn it
            // is. So instead the same standing advantage is read from both ends. X is better
            // in both positions below; only the player being asked changes.
            TicTacToe xToMove = play(0, 4, 1, 8);
            assertEquals(Player.FIRST, xToMove.sideToMove());
            assertTrue(xToMove.evaluate() > 0,
                    "X has two in a row and is to move, so this must be positive: "
                            + xToMove.evaluate());

            TicTacToe oToMove = play(0, 4, 1, 8, 3);
            assertEquals(Player.SECOND, oToMove.sideToMove());
            assertTrue(oToMove.evaluate() < 0,
                    "X is still better, but O is now the one being asked, so the same "
                            + "advantage must read negative: " + oToMove.evaluate());
        }
    }

    static TicTacToe play(int... cells) {
        TicTacToe game = new TicTacToe();
        for (int cell : cells) {
            game.play(cell);
        }
        return game;
    }
}
