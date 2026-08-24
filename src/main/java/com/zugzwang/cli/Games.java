package com.zugzwang.cli;

import com.zugzwang.core.Game;
import com.zugzwang.games.checkers.Checkers;
import com.zugzwang.games.chess.Chess;
import com.zugzwang.games.go.Go;
import com.zugzwang.games.othello.Othello;
import com.zugzwang.games.tictactoe.TicTacToe;

import java.util.List;
import java.util.function.Supplier;

/**
 * Maps a name on the command line to a game.
 *
 * <h2>The one unchecked cast in the project, and why it is here</h2>
 *
 * <p>Every game is a {@code Game<M>} for its own move type: {@code Integer} for Othello and
 * Go, a record for chess and draughts. That is what makes the engine type-safe -- a chess
 * move cannot be handed to a Go board -- and it is exactly what a command line cannot express,
 * because the move type is not known until a string has been read at runtime.
 *
 * <p>The cast to {@code Game<Object>} is confined to this one method. It is safe because the
 * command line never constructs a move: it only ever passes moves back to the same game they
 * came from, through {@link Game#parse} and {@link Game#describe}. Nothing downstream needs
 * the type, so nothing downstream can violate it.
 */
public final class Games {

    private Games() {
    }

    public static final List<String> NAMES =
            List.of("chess", "checkers", "othello", "go", "tictactoe");

    /**
     * @param name    one of {@link #NAMES}
     * @param options game-specific: a FEN for chess, a board size and komi for Go
     */
    @SuppressWarnings("unchecked")
    public static Supplier<Game<Object>> factory(String name, List<String> options) {
        Supplier<? extends Game<?>> supplier = switch (name.toLowerCase()) {
            case "chess" -> {
                String fen = options.isEmpty() ? Chess.START_FEN : String.join(" ", options);
                yield () -> new Chess(fen);
            }
            case "checkers", "draughts" -> Checkers::new;
            case "othello", "reversi" -> Othello::new;
            case "go" -> {
                int size = options.isEmpty() ? 9 : Integer.parseInt(options.get(0));
                double komi = options.size() < 2 ? 6.5 : Double.parseDouble(options.get(1));
                yield () -> new Go(size, komi);
            }
            case "tictactoe", "ttt" -> TicTacToe::new;
            default -> throw new IllegalArgumentException(
                    "unknown game '" + name + "'; try one of " + NAMES);
        };
        return (Supplier<Game<Object>>) supplier;
    }

    public static Supplier<Game<Object>> factory(String name) {
        return factory(name, List.of());
    }

    /** A one-line description of each game, for the help text. */
    public static String describe(String name) {
        return switch (name) {
            case "chess" -> "chess, with every rule -- castling, en passant, promotion, "
                    + "the fifty-move rule, repetition and insufficient material";
            case "checkers" -> "English draughts: compulsory capture, multiple jumps, "
                    + "crowning ends the move";
            case "othello" -> "Othello on bitboards, with passing";
            case "go" -> "Go with area scoring, positional superko and komi "
                    + "(options: size, komi)";
            case "tictactoe" -> "noughts and crosses, small enough to solve outright";
            default -> "";
        };
    }
}
