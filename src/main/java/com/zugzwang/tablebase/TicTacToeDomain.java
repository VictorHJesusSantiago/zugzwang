package com.zugzwang.tablebase;

import com.zugzwang.core.Game;
import com.zugzwang.games.tictactoe.TicTacToe;

/**
 * Every tic-tac-toe position, as a base-three number.
 *
 * <p>Three states per cell, nine cells: 19,683 indices, of which about a third are positions
 * that can actually occur. Solving it takes a few milliseconds and it is worth doing for one
 * reason -- it is the only domain in this package small enough that the tablebase can be
 * checked, position by position, against an independent exhaustive search. If the solver
 * disagrees with alpha-beta on any of five thousand positions, one of them is wrong, and both
 * are supposed to be exact.
 *
 * <p>The side to move is not encoded. It does not need to be: the players alternate, so the
 * counts of the two symbols determine whose turn it is, and any board where those counts
 * cannot both be reached is simply not a position.
 */
public final class TicTacToeDomain implements TablebaseDomain<Integer> {

    private static final int SIZE = 19_683;      // three to the ninth

    @Override
    public String name() {
        return "tictactoe";
    }

    @Override
    public int size() {
        return SIZE;
    }

    @Override
    public Game<Integer> position(int index) {
        byte[] cells = new byte[9];
        int remaining = index;
        for (int cell = 0; cell < 9; cell++) {
            cells[cell] = (byte) (remaining % 3);
            remaining /= 3;
        }

        TicTacToe game = TicTacToe.fromCells(cells);
        if (game == null) {
            return null;        // the counts do not alternate, so this board never occurs
        }

        // Both players holding a completed line is impossible: the game would have stopped at
        // the first one. Encodings produce such boards freely and they must be rejected, or
        // the solver spends its time deciding the value of positions that cannot happen.
        if (hasLine(cells, (byte) 1) && hasLine(cells, (byte) 2)) {
            return null;
        }
        return game;
    }

    private static boolean hasLine(byte[] cells, byte player) {
        int[][] lines = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6},
        };
        for (int[] line : lines) {
            if (cells[line[0]] == player && cells[line[1]] == player && cells[line[2]] == player) {
                return true;
            }
        }
        return false;
    }

    @Override
    public int index(Game<Integer> game) {
        if (!(game instanceof TicTacToe position)) {
            return -1;
        }
        byte[] cells = position.cells();

        int index = 0;
        for (int cell = 8; cell >= 0; cell--) {
            index = index * 3 + cells[cell];
        }
        return index;
    }
}
