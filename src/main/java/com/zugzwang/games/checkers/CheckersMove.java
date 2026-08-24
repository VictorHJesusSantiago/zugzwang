package com.zugzwang.games.checkers;

import java.util.List;

/**
 * A draughts move, which is not always a single step.
 *
 * <p>A multiple jump is one move, not several. That matters everywhere: the opponent does
 * not get a turn between the jumps, the search must treat the whole sequence as one ply, and
 * a jump sequence that is begun must be finished. So the move carries its entire path.
 *
 * <p>Both fields are lists rather than arrays, and that is not a style preference. A record
 * with an array field inherits array identity for {@code equals} and {@code hashCode}, so two
 * identical moves would compare unequal -- which would break the opening book, break the
 * transposition table's best-move slot, and break move ordering, all silently, because
 * everything would still be legal and the engine would merely play worse.
 *
 * @param path     every square the piece occupies, from origin to destination
 * @param captured the squares whose pieces are removed, in the order they are jumped
 */
public record CheckersMove(List<Integer> path, List<Integer> captured) {

    public CheckersMove {
        path = List.copyOf(path);
        captured = List.copyOf(captured);
        if (path.size() < 2) {
            throw new IllegalArgumentException("a move goes from somewhere to somewhere else");
        }
    }

    public int from() {
        return path.get(0);
    }

    public int to() {
        return path.get(path.size() - 1);
    }

    public boolean isCapture() {
        return !captured.isEmpty();
    }

    /** Standard draughts notation: {@code 11-15} for a step, {@code 11x18x25} for a jump. */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        String separator = isCapture() ? "x" : "-";
        for (int i = 0; i < path.size(); i++) {
            if (i > 0) {
                text.append(separator);
            }
            text.append(path.get(i));
        }
        return text.toString();
    }
}
