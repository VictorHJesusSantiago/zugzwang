package com.zugzwang.games.tictactoe;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;

import java.util.ArrayList;
import java.util.List;

/**
 * Noughts and crosses, on a 3x3 board.
 *
 * <p>Trivial as a game and indispensable as an instrument. It is small enough to solve
 * exhaustively -- 5,478 reachable positions, 255,168 distinct complete games -- so every
 * claim a search algorithm makes about it can be checked against ground truth rather than
 * against another search. Alpha-beta must return exactly the value plain minimax returns;
 * Monte Carlo tree search, given enough playouts, must converge to the same move; the game
 * is a draw with best play, and any engine here that does not draw against itself has a bug
 * that would be invisible in chess.
 *
 * <p>Moves are the cell index 0..8, reading left to right and top to bottom.
 */
public final class TicTacToe implements Game<Integer> {

    private static final int[][] LINES = {
        {0, 1, 2}, {3, 4, 5}, {6, 7, 8},   // rows
        {0, 3, 6}, {1, 4, 7}, {2, 5, 8},   // columns
        {0, 4, 8}, {2, 4, 6},              // diagonals
    };

    private static final Zobrist ZOBRIST = new Zobrist(2, 9, 0);

    /** {@code 0} empty, {@code 1} first player, {@code 2} second player. */
    private final byte[] cells = new byte[9];
    private final int[] history = new int[9];

    private Player sideToMove = Player.FIRST;
    private int ply;
    private long hash;

    @Override
    public String name() {
        return "tictactoe";
    }

    @Override
    public Player sideToMove() {
        return sideToMove;
    }

    @Override
    public List<Integer> legalMoves() {
        List<Integer> moves = new ArrayList<>(9);
        if (winner() != null) {
            return moves;
        }
        for (int cell = 0; cell < 9; cell++) {
            if (cells[cell] == 0) {
                moves.add(cell);
            }
        }
        return moves;
    }

    @Override
    public void play(Integer move) {
        int cell = move;
        cells[cell] = (byte) (sideToMove.index() + 1);
        hash ^= ZOBRIST.piece(sideToMove.index(), cell);
        hash ^= ZOBRIST.side();
        history[ply++] = cell;
        sideToMove = sideToMove.opponent();
    }

    @Override
    public void undo() {
        int cell = history[--ply];
        sideToMove = sideToMove.opponent();
        cells[cell] = 0;
        hash ^= ZOBRIST.piece(sideToMove.index(), cell);
        hash ^= ZOBRIST.side();
    }

    @Override
    public Outcome outcome() {
        Player winner = winner();
        if (winner != null) {
            return Outcome.win(winner, "three in a row");
        }
        for (byte cell : cells) {
            if (cell == 0) {
                return Outcome.ongoing();
            }
        }
        return Outcome.draw("board full");
    }

    private Player winner() {
        for (int[] line : LINES) {
            byte first = cells[line[0]];
            if (first != 0 && cells[line[1]] == first && cells[line[2]] == first) {
                return Player.of(first - 1);
            }
        }
        return null;
    }

    @Override
    public long hash() {
        return hash;
    }

    @Override
    public Game<Integer> copy() {
        TicTacToe copy = new TicTacToe();
        System.arraycopy(cells, 0, copy.cells, 0, 9);
        System.arraycopy(history, 0, copy.history, 0, 9);
        copy.sideToMove = sideToMove;
        copy.ply = ply;
        copy.hash = hash;
        return copy;
    }

    /**
     * Counts two-in-a-rows with the third cell empty.
     *
     * <p>Barely a heuristic, and that is the point: the search reaches terminal positions
     * from the opening move, so the evaluation is never consulted for anything that matters.
     * It exists so that the generic search code has the same shape here as it does in chess.
     */
    @Override
    public int evaluate() {
        int score = 0;
        for (int[] line : LINES) {
            int mine = 0;
            int theirs = 0;
            for (int cell : line) {
                if (cells[cell] == sideToMove.index() + 1) {
                    mine++;
                } else if (cells[cell] != 0) {
                    theirs++;
                }
            }
            if (theirs == 0) {
                score += mine * mine;
            }
            if (mine == 0) {
                score -= theirs * theirs;
            }
        }
        return score * 10;
    }

    @Override
    public int ply() {
        return ply;
    }

    @Override
    public int remainingPlyBound() {
        int empty = 0;
        for (byte cell : cells) {
            if (cell == 0) {
                empty++;
            }
        }
        return empty;
    }

    @Override
    public String label(Player player) {
        return player == Player.FIRST ? "X" : "O";
    }

    @Override
    public String render() {
        StringBuilder text = new StringBuilder();
        for (int row = 0; row < 3; row++) {
            text.append("  ");
            for (int column = 0; column < 3; column++) {
                int cell = row * 3 + column;
                text.append(symbol(cells[cell]));
                if (column < 2) {
                    text.append(" | ");
                }
            }
            text.append('\n');
            if (row < 2) {
                text.append("  ---------\n");
            }
        }
        return text.toString();
    }

    private char symbol(byte value) {
        return value == 0 ? '.' : value == 1 ? 'X' : 'O';
    }

    @Override
    public String describe(Integer move) {
        return String.valueOf((char) ('a' + move % 3)) + (3 - move / 3);
    }

    @Override
    public Integer parse(String text) {
        String trimmed = text.trim().toLowerCase();
        for (Integer move : legalMoves()) {
            if (describe(move).equals(trimmed) || String.valueOf(move).equals(trimmed)) {
                return move;
            }
        }
        return null;
    }

    /**
     * Builds a position from raw cells: {@code 0} empty, {@code 1} first player, {@code 2}
     * second. The side to move follows from the counts, since the players strictly alternate.
     *
     * @return the position, or {@code null} if those counts cannot occur in a real game
     */
    public static TicTacToe fromCells(byte[] cells) {
        int first = 0;
        int second = 0;
        for (byte cell : cells) {
            if (cell == 1) {
                first++;
            } else if (cell == 2) {
                second++;
            }
        }
        if (first != second && first != second + 1) {
            return null;
        }

        TicTacToe game = new TicTacToe();
        System.arraycopy(cells, 0, game.cells, 0, 9);
        game.sideToMove = first == second ? Player.FIRST : Player.SECOND;
        game.ply = first + second;
        game.hash = 0;
        for (int cell = 0; cell < 9; cell++) {
            if (cells[cell] != 0) {
                game.hash ^= ZOBRIST.piece(cells[cell] - 1, cell);
            }
        }
        if (game.sideToMove == Player.SECOND) {
            game.hash ^= ZOBRIST.side();
        }
        return game;
    }

    /** The raw board, for tests and for the tablebase indexer. */
    public byte[] cells() {
        return cells.clone();
    }
}
