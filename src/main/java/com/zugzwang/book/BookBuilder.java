package com.zugzwang.book;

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
 * Builds an opening book by playing games and remembering what worked.
 *
 * <p>There is no corpus of grandmaster games here to import, so the book is grown from
 * self-play. That works, with one condition that is easy to miss: the games have to be
 * different from each other. Two deterministic engines play the same game every time, and a
 * thousand repetitions of one game is a book containing one line, with a thousand games of
 * apparent evidence behind every move in it.
 *
 * <p>So the first few plies of every game are randomised, and the randomisation is weighted
 * towards moves the search actually likes rather than being uniform. Uniform random openings
 * fill the book with positions no engine would ever reach; searching only the engine's own
 * preference fills it with one line. Sampling among the top few is the compromise, and the
 * width of that sampling is the single most important parameter here.
 */
public final class BookBuilder<M> {

    private final Supplier<Game<M>> startingPosition;
    private final Engine<M> engine;
    private final Random random;

    private int randomPlies = 4;
    private int candidateWidth = 3;
    private int bookDepth = 16;
    private SearchLimits limits = SearchLimits.nodes(20_000);
    private Consumer<String> log = message -> { };

    public BookBuilder(Supplier<Game<M>> startingPosition, Engine<M> engine, long seed) {
        this.startingPosition = startingPosition;
        this.engine = engine;
        this.random = new Random(seed);
    }

    /** How many opening plies are chosen by sampling rather than by the engine's preference. */
    public BookBuilder<M> randomPlies(int plies) {
        this.randomPlies = plies;
        return this;
    }

    /** How many of the best moves the sampling chooses among. */
    public BookBuilder<M> candidateWidth(int width) {
        this.candidateWidth = Math.max(1, width);
        return this;
    }

    /** How deep into each game the book records. */
    public BookBuilder<M> bookDepth(int plies) {
        this.bookDepth = plies;
        return this;
    }

    public BookBuilder<M> limits(SearchLimits limits) {
        this.limits = limits;
        return this;
    }

    public BookBuilder<M> onProgress(Consumer<String> log) {
        this.log = log == null ? message -> { } : log;
        return this;
    }

    public OpeningBook build(int games) {
        Game<M> template = startingPosition.get();
        OpeningBook book = new OpeningBook(template.name());

        int[] results = new int[3];

        for (int number = 1; number <= games; number++) {
            Game<M> game = startingPosition.get();
            List<M> moves = new ArrayList<>();

            while (!game.isTerminal() && moves.size() < 400) {
                M move = moves.size() < randomPlies
                        ? sample(game)
                        : engine.bestMove(game, limits);
                if (move == null) {
                    break;
                }
                moves.add(move);
                game.play(move);
            }

            Outcome outcome = game.outcome();
            Player winner = outcome.finished() && !outcome.isDraw() ? outcome.winner() : null;
            results[winner == null ? 1 : winner == Player.FIRST ? 0 : 2]++;

            book.recordGame(startingPosition.get(), moves, winner, bookDepth);

            if (number % Math.max(1, games / 10) == 0) {
                log.accept(String.format("  %d/%d games -- %s (%,d positions so far)",
                        number, games, outcome, book.positionCount()));
            }
        }

        log.accept(String.format("  first player won %d, drew %d, lost %d",
                results[0], results[1], results[2]));
        return book;
    }

    /**
     * Picks among the engine's favourite few moves.
     *
     * <p>Each candidate is searched, the list is sorted, and one of the top few is taken at
     * random. That costs a search per candidate and is worth it: the alternative -- a
     * uniformly random opening move -- produces book positions that no engine playing the
     * game would ever actually reach, so the statistics attached to them describe a game
     * nobody is playing.
     */
    private M sample(Game<M> game) {
        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return null;
        }
        if (moves.size() == 1) {
            return moves.get(0);
        }

        record Scored<T>(T move, int score) { }
        List<Scored<M>> scored = new ArrayList<>(moves.size());

        for (M move : moves) {
            game.play(move);
            // The score comes back from the opponent's point of view, so it is negated to
            // become ours. Forgetting this builds a book of the worst available moves, which
            // then look thoroughly researched.
            int score = -engine.search(game, limits).score();
            game.undo();
            scored.add(new Scored<>(move, score));
        }

        scored.sort((a, b) -> b.score() - a.score());
        int width = Math.min(candidateWidth, scored.size());
        return scored.get(random.nextInt(width)).move();
    }
}
