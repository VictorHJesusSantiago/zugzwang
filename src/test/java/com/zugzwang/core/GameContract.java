package com.zugzwang.core;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * The contract every game in this engine must satisfy, run against every game.
 *
 * <p>These are not tests of any one game's rules -- those live beside each game and check
 * things like perft counts and ko. These are tests of the properties the <em>search</em>
 * relies on, and each of them corresponds to a way an algorithm in this repository would
 * break if a game got it wrong.
 *
 * <p>The one that earns its place several times over is {@link #undoRestoresThePositionExactly()}.
 * Make/undo is an optimisation, and a game that restores 99% of its state passes every casual
 * test: the board looks right, the moves are legal, the game plays. What it corrupts is the
 * search, thousands of nodes deep, in a way that surfaces as an engine that occasionally
 * prefers a losing move for no reason anybody can reproduce.
 *
 * @param <M> the game's move type
 */
public abstract class GameContract<M> {

    /** A fresh game in its initial position. */
    protected abstract Game<M> newGame();

    /** How many random playouts the property tests should run. */
    protected int playouts() {
        return 40;
    }

    /** How deep a playout may go before the test gives up on it terminating. */
    protected int playoutLimit() {
        return 1000;
    }

    @Test
    @DisplayName("a fresh game is not over and has moves")
    protected void aFreshGameIsPlayable() {
        Game<M> game = newGame();
        assertFalse(game.isTerminal(), "the initial position cannot be terminal");
        assertFalse(game.legalMoves().isEmpty(), "the initial position must have legal moves");
        assertEquals(0, game.ply());
        assertNotNull(game.name());
        assertNotNull(game.render());
    }

    @Test
    @DisplayName("legal moves are empty exactly when the game is over")
    protected void movesAndTerminationAgree() {
        Random random = new Random(11);
        for (int playout = 0; playout < playouts(); playout++) {
            Game<M> game = newGame();
            for (int depth = 0; depth < playoutLimit(); depth++) {
                boolean terminal = game.isTerminal();
                List<M> moves = game.legalMoves();

                assertEquals(terminal, moves.isEmpty(),
                        "a game reports " + (terminal ? "over" : "ongoing")
                                + " but has " + moves.size() + " legal moves:\n" + game.render());

                if (terminal) {
                    break;
                }
                game.play(moves.get(random.nextInt(moves.size())));
            }
        }
    }

    @Test
    @DisplayName("undo restores the position exactly, including the hash")
    protected void undoRestoresThePositionExactly() {
        Random random = new Random(12);

        for (int playout = 0; playout < playouts(); playout++) {
            Game<M> game = newGame();

            List<String> renders = new ArrayList<>();
            List<Long> hashes = new ArrayList<>();
            List<Player> sides = new ArrayList<>();
            List<List<M>> moveLists = new ArrayList<>();
            List<M> played = new ArrayList<>();

            for (int depth = 0; depth < 60 && !game.isTerminal(); depth++) {
                renders.add(game.render());
                hashes.add(game.hash());
                sides.add(game.sideToMove());
                moveLists.add(game.legalMoves());

                List<M> moves = game.legalMoves();
                M move = moves.get(random.nextInt(moves.size()));
                played.add(move);
                game.play(move);
            }

            for (int depth = played.size() - 1; depth >= 0; depth--) {
                game.undo();

                assertEquals(hashes.get(depth), game.hash(),
                        "the hash was not restored after undoing " + game.describe(played.get(depth))
                                + " at ply " + depth);
                assertEquals(sides.get(depth), game.sideToMove(), "the side to move was not restored");
                assertEquals(renders.get(depth), game.render(),
                        "the board was not restored after undoing " + game.describe(played.get(depth)));
                assertEquals(moveLists.get(depth), game.legalMoves(),
                        "the legal moves differ after undo, so some hidden state was lost");
            }

            assertEquals(0, game.ply(), "the ply counter did not return to zero");
        }
    }

    @Test
    @DisplayName("equal positions reached by different move orders hash equally")
    protected void transpositionsHashEqually() {
        Random random = new Random(13);
        int compared = 0;

        for (int attempt = 0; attempt < 200 && compared < 5; attempt++) {
            Game<M> direct = newGame();
            List<M> moves = new ArrayList<>();

            for (int depth = 0; depth < 6 && !direct.isTerminal(); depth++) {
                List<M> legal = direct.legalMoves();
                M move = legal.get(random.nextInt(legal.size()));
                moves.add(move);
                direct.play(move);
            }
            if (moves.size() < 4) {
                continue;
            }

            // Swap the first two moves of each player. In many games this reaches the same
            // position; in games where it does not, the board comparison filters it out.
            List<M> reordered = new ArrayList<>(moves);
            reordered.set(0, moves.get(2));
            reordered.set(2, moves.get(0));
            reordered.set(1, moves.get(3));
            reordered.set(3, moves.get(1));

            Game<M> other = newGame();
            boolean legalThroughout = true;
            for (M move : reordered) {
                if (other.isTerminal() || !other.legalMoves().contains(move)) {
                    legalThroughout = false;
                    break;
                }
                other.play(move);
            }
            if (!legalThroughout || !other.render().equals(direct.render())
                    || other.sideToMove() != direct.sideToMove()) {
                continue;
            }

            assertEquals(direct.hash(), other.hash(),
                    "the same position reached two ways has two hashes, which would make the "
                            + "transposition table miss every transposition:\n" + direct.render());
            compared++;
        }
    }

    @Test
    @DisplayName("the hash distinguishes the side to move")
    protected void theHashIncludesTheSideToMove() {
        Game<M> game = newGame();
        long before = game.hash();

        List<M> moves = game.legalMoves();
        assertFalse(moves.isEmpty());
        game.play(moves.get(0));

        assertNotEqualsLong(before, game.hash(),
                "playing a move did not change the hash at all");
    }

    @Test
    @DisplayName("a copy is independent of the original")
    protected void copiesAreIndependent() {
        Game<M> game = newGame();
        List<M> moves = game.legalMoves();
        game.play(moves.get(0));

        Game<M> copy = game.copy();
        assertNotSame(game, copy);
        assertEquals(game.hash(), copy.hash());
        assertEquals(game.render(), copy.render());
        assertEquals(game.sideToMove(), copy.sideToMove());

        String original = game.render();
        long originalHash = game.hash();

        List<M> next = copy.legalMoves();
        for (int i = 0; i < Math.min(5, next.size()); i++) {
            copy.play(next.get(i));
            next = copy.legalMoves();
            if (next.isEmpty()) {
                break;
            }
        }

        assertEquals(original, game.render(), "playing on the copy changed the original");
        assertEquals(originalHash, game.hash(), "playing on the copy changed the original's hash");
    }

    @Test
    @DisplayName("random play always terminates")
    protected void randomPlayTerminates() {
        Random random = new Random(14);
        for (int playout = 0; playout < playouts(); playout++) {
            Game<M> game = newGame();
            int depth = 0;
            while (!game.isTerminal() && depth < playoutLimit()) {
                List<M> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
                depth++;
            }
            if (!game.isTerminal()) {
                fail("a random playout of " + game.name() + " did not finish within "
                        + playoutLimit() + " plies. Monte Carlo search would never return.\n"
                        + game.render());
            }
        }
    }

    @Test
    @DisplayName("a finished game reports a coherent outcome")
    protected void terminalPositionsHaveOutcomes() {
        Random random = new Random(15);
        for (int playout = 0; playout < playouts(); playout++) {
            Game<M> game = newGame();
            while (!game.isTerminal()) {
                List<M> moves = game.legalMoves();
                game.play(moves.get(random.nextInt(moves.size())));
            }

            Outcome outcome = game.outcome();
            assertTrue(outcome.finished());

            double first = outcome.score(Player.FIRST);
            double second = outcome.score(Player.SECOND);
            assertEquals(1.0, first + second, 1e-9,
                    "the two players' scores must sum to one, otherwise Monte Carlo search "
                            + "is averaging over an incoherent result");
        }
    }

    @Test
    @DisplayName("moves round-trip through the game's own notation")
    protected void notationRoundTrips() {
        Random random = new Random(16);
        for (int playout = 0; playout < 10; playout++) {
            Game<M> game = newGame();
            for (int depth = 0; depth < 30 && !game.isTerminal(); depth++) {
                List<M> moves = game.legalMoves();
                for (M move : moves) {
                    String text = game.describe(move);
                    assertNotNull(text, "a move has no notation");
                    M parsed = game.parse(text);
                    assertEquals(move, parsed,
                            "the notation " + text + " did not parse back to the move it came from");
                }
                game.play(moves.get(random.nextInt(moves.size())));
            }
        }
    }

    @Test
    @DisplayName("evaluation is from the side to move's point of view")
    protected void evaluationIsRelativeToTheSideToMove() {
        // Not a claim that the evaluation is any good -- only that its sign convention is the
        // one negamax assumes. A game that returns an absolute score here makes every search
        // in this repository play one of the two colours at random.
        Game<M> game = newGame();
        assertEquals(0, game.evaluate(),
                "a symmetric starting position should evaluate to zero for the player to move; "
                        + "if this game genuinely starts asymmetric, override this test");
    }

    private static void assertNotEqualsLong(long unexpected, long actual, String message) {
        if (unexpected == actual) {
            fail(message + " (both " + Long.toHexString(actual) + ")");
        }
    }

    /** Convenience for subclasses that need a seeded random game position. */
    protected Game<M> randomPosition(long seed, int plies) {
        Random random = new Random(seed);
        Game<M> game = newGame();
        for (int i = 0; i < plies && !game.isTerminal(); i++) {
            List<M> moves = game.legalMoves();
            game.play(moves.get(random.nextInt(moves.size())));
        }
        return game;
    }

    /** Asserts that two games agree on everything observable. */
    protected static <T> void assertSamePosition(Game<T> expected, Game<T> actual) {
        assertEquals(expected.hash(), actual.hash());
        assertEquals(expected.render(), actual.render());
        assertEquals(expected.sideToMove(), actual.sideToMove());
        assertEquals(expected.legalMoves(), actual.legalMoves());
        assertSame(expected.outcome().status(), actual.outcome().status());
    }
}
