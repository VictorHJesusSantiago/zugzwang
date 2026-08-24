package com.zugzwang.match;

import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Plays engines against each other and reports what happened.
 *
 * <h2>Colours alternate</h2>
 *
 * <p>Every game in most of these is worth more to one side than the other -- white is better
 * in chess, black moves first in Othello and Go, and the first player is never worse in
 * tic-tac-toe. A match where one engine always moves first measures the advantage of moving
 * first at least as much as it measures the engines, so the colours swap every game and the
 * match length is forced to be even.
 *
 * <h2>Openings are randomised</h2>
 *
 * <p>Two deterministic engines play the same game every time. Without a few random opening
 * plies, a hundred-game match is one game reported a hundred times -- and the fact that it is
 * a hundred to nil looks like overwhelming evidence rather than the single data point it
 * actually is. The same opening is used for both games of a pair, once with each engine
 * moving first, so neither side gets the easier position.
 */
public final class Arena<M> {

    private final Supplier<Game<M>> startingPosition;
    private SearchLimits limits = SearchLimits.nodes(10_000);
    private int openingPlies = 2;
    private int maximumPlies = 500;
    private long seed = 1;
    private Consumer<String> log = message -> { };
    private boolean recordMoves;

    public Arena(Supplier<Game<M>> startingPosition) {
        this.startingPosition = startingPosition;
    }

    public Arena<M> limits(SearchLimits limits) {
        this.limits = limits;
        return this;
    }

    /** How many random plies open each pair of games. Zero for a strict head-to-head. */
    public Arena<M> openingPlies(int plies) {
        this.openingPlies = plies;
        return this;
    }

    public Arena<M> maximumPlies(int plies) {
        this.maximumPlies = plies;
        return this;
    }

    public Arena<M> seed(long seed) {
        this.seed = seed;
        return this;
    }

    public Arena<M> onProgress(Consumer<String> log) {
        this.log = log == null ? message -> { } : log;
        return this;
    }

    /** Keeps the move list of every game, for printing or saving. */
    public Arena<M> recordMoves(boolean record) {
        this.recordMoves = record;
        return this;
    }

    /**
     * Plays a match.
     *
     * @param games rounded up to an even number, so both engines play each colour equally
     */
    public MatchResult<M> play(Engine<M> first, Engine<M> second, int games) {
        int pairs = (games + 1) / 2;
        Random random = new Random(seed);

        int firstWins = 0;
        int draws = 0;
        int secondWins = 0;
        List<MatchResult.GameRecord<M>> records = new ArrayList<>();

        for (int pair = 0; pair < pairs; pair++) {
            List<M> opening = randomOpening(random);

            for (int swap = 0; swap < 2; swap++) {
                Engine<M> movesFirst = swap == 0 ? first : second;
                Engine<M> movesSecond = swap == 0 ? second : first;

                movesFirst.reset();
                movesSecond.reset();

                MatchResult.GameRecord<M> record = playOne(movesFirst, movesSecond, opening);
                if (recordMoves) {
                    records.add(record);
                }

                // The outcome is in terms of who moved first; translate it back to which
                // engine that was. Getting this the wrong way round on the swapped games
                // produces a match that always comes out dead level, which looks plausible.
                Player winner = record.outcome().finished() && !record.outcome().isDraw()
                        ? record.outcome().winner() : null;

                if (winner == null) {
                    draws++;
                } else {
                    boolean firstEngineWon = (winner == Player.FIRST) == (swap == 0);
                    if (firstEngineWon) {
                        firstWins++;
                    } else {
                        secondWins++;
                    }
                }
            }

            if ((pair + 1) % Math.max(1, pairs / 10) == 0) {
                log.accept(String.format("  %d/%d games: %s %d - %d %s (%d drawn)",
                        (pair + 1) * 2, pairs * 2, first.name(), firstWins, secondWins,
                        second.name(), draws));
            }
        }

        return new MatchResult<>(first.name(), second.name(),
                firstWins, draws, secondWins, records);
    }

    private MatchResult.GameRecord<M> playOne(Engine<M> movesFirst, Engine<M> movesSecond,
                                              List<M> opening) {
        Game<M> game = startingPosition.get();
        List<M> moves = new ArrayList<>();

        for (M move : opening) {
            if (game.isTerminal() || !game.legalMoves().contains(move)) {
                break;
            }
            game.play(move);
            moves.add(move);
        }

        while (!game.isTerminal() && moves.size() < maximumPlies) {
            Engine<M> toMove = game.sideToMove() == Player.FIRST ? movesFirst : movesSecond;
            M move = toMove.bestMove(game, limits);

            if (move == null || !game.legalMoves().contains(move)) {
                // An engine that returns an illegal move forfeits, and says so loudly. The
                // alternative -- playing it anyway -- corrupts the position and turns a bug
                // in one engine into nonsense results for both.
                throw new IllegalStateException(toMove.name() + " returned "
                        + (move == null ? "no move" : "the illegal move " + move)
                        + " in:\n" + game.render());
            }
            game.play(move);
            moves.add(move);
        }

        Outcome outcome = game.isTerminal() ? game.outcome()
                : Outcome.draw("move limit reached");
        return new MatchResult.GameRecord<>(moves, outcome, game.render());
    }

    private List<M> randomOpening(Random random) {
        List<M> opening = new ArrayList<>();
        if (openingPlies <= 0) {
            return opening;
        }

        Game<M> game = startingPosition.get();
        for (int ply = 0; ply < openingPlies && !game.isTerminal(); ply++) {
            List<M> moves = game.legalMoves();
            M move = moves.get(random.nextInt(moves.size()));
            opening.add(move);
            game.play(move);
        }
        return opening;
    }
}
