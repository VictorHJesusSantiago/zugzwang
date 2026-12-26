package com.zugzwang.book;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.core.Zobrist;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * A store of known-good opening moves, keyed by position.
 *
 * <p>The opening is the part of the game where search is least useful and knowledge is most
 * available. A twelve-ply search from the starting position of chess sees almost nothing that
 * a century of published theory has not already settled, and it takes several seconds to see
 * it. A book move takes microseconds and is better.
 *
 * <p>There is a second reason, less often stated and more important for an engine that plays
 * itself: without a book, two deterministic engines play the same game every time. A
 * hundred-game match between them is one game reported a hundred times, and the result is
 * meaningless. Weighted random selection from a book is what makes a match a measurement.
 *
 * <h2>What is stored</h2>
 *
 * <p>Positions are keyed by Zobrist hash and moves by their notation, not by any internal
 * encoding. Both choices are deliberate. The hash makes lookup a single map access and makes
 * the file independent of how any game numbers its squares -- and it works because the
 * Zobrist keys are generated from a fixed seed, which is the whole reason
 * {@link Zobrist#SEED} is a constant rather than random per run. The notation makes the file
 * readable, diffable, and correctable by hand, which a binary format of packed move integers
 * is not.
 */
public final class OpeningBook {

    private static final long MAX_FILE_BYTES = 16L * 1024 * 1024;
    private static final int MAX_BOOK_ROWS = 250_000;
    private static final int MAX_TOTAL_LINES = MAX_BOOK_ROWS + 100;
    private static final int MAX_LINE_LENGTH = 4_096;
    private static final int MAX_GAMES_PER_MOVE = 1_000_000;
    private static final int MAX_MOVES_PER_POSITION = 1_024;

    private final String gameName;
    private final Map<Long, List<Entry>> positions = new HashMap<>();

    public OpeningBook(String gameName) {
        this.gameName = gameName;
    }

    public String gameName() {
        return gameName;
    }

    public int positionCount() {
        return positions.size();
    }

    public int moveCount() {
        return positions.values().stream().mapToInt(List::size).sum();
    }

    /** One move known in one position, with the record it has compiled. */
    public static final class Entry {

        private final String notation;
        private int weight;
        private int wins;
        private int draws;
        private int losses;

        Entry(String notation, int weight, int wins, int draws, int losses) {
            this.notation = notation;
            this.weight = weight;
            this.wins = wins;
            this.draws = draws;
            this.losses = losses;
        }

        public String notation() {
            return notation;
        }

        public int weight() {
            return weight;
        }

        public int games() {
            return wins + draws + losses;
        }

        /**
         * The move's record, from the point of view of the player who played it.
         *
         * <p>A draw counts as half, which is the convention every chess result table uses and
         * the same scale {@link com.zugzwang.core.Outcome#score} works on -- so a book score
         * and a Monte Carlo win rate mean the same thing and can be compared directly.
         */
        public double score() {
            int games = games();
            return games == 0 ? 0.5 : (wins + 0.5 * draws) / games;
        }

        void record(double result) {
            if (games() >= MAX_GAMES_PER_MOVE) {
                throw new IllegalStateException("book entry reached the game-count limit");
            }
            if (result > 0.75) {
                wins++;
            } else if (result < 0.25) {
                losses++;
            } else {
                draws++;
            }
            weight++;
        }

        @Override
        public String toString() {
            return String.format("%s (%d games, %.0f%%)", notation, games(), score() * 100);
        }
    }

    // ------------------------------------------------------------------ lookup

    /** Every book move for a position, best first, or an empty list if it is not in the book. */
    public <M> List<Entry> entriesFor(Game<M> game) {
        List<Entry> entries = positions.get(game.hash());
        return entries == null ? List.of() : List.copyOf(entries);
    }

    /**
     * The book's best move, or {@code null} if the position is not in the book.
     *
     * <p>Best means best-scoring among moves with enough games behind them to mean anything.
     * A move played once and won is not a 100% move; it is a move with one game.
     */
    public <M> M bestMove(Game<M> game, int minimumGames) {
        Entry best = null;
        for (Entry entry : entriesFor(game)) {
            if (entry.games() < minimumGames) {
                continue;
            }
            if (best == null || entry.score() > best.score()
                    || entry.score() == best.score() && entry.games() > best.games()) {
                best = entry;
            }
        }
        return best == null ? null : resolve(game, best);
    }

    /**
     * A move chosen at random, weighted by how often it has been played.
     *
     * <p>This is the mode to use in a match. Always playing the best book move makes every
     * game identical; ignoring the weights makes the engine play a dubious sideline as
     * readily as a main line.
     */
    public <M> M randomMove(Game<M> game, Random random) {
        List<Entry> entries = entriesFor(game);
        if (entries.isEmpty()) {
            return null;
        }

        long total = 0;
        for (Entry entry : entries) {
            total += Math.max(1, entry.weight);
        }
        long pick = random.nextLong(total);

        for (Entry entry : entries) {
            pick -= Math.max(1, entry.weight);
            if (pick < 0) {
                return resolve(game, entry);
            }
        }
        return resolve(game, entries.get(0));
    }

    /**
     * Turns a stored notation back into a move that is legal here.
     *
     * <p>Returning {@code null} rather than throwing when it does not parse is deliberate. A
     * book is data, quite possibly edited by hand or built for a slightly different variant,
     * and a stale line in it should cost the engine a book hit, not the game. The one thing
     * it must never do is hand back a move that is not legal in this position.
     */
    private <M> M resolve(Game<M> game, Entry entry) {
        M move = game.parse(entry.notation());
        if (move == null) {
            return null;
        }
        return game.legalMoves().contains(move) ? move : null;
    }

    // ------------------------------------------------------------------ building

    /** Records that a move was played in a position, and how the game went for the mover. */
    public <M> void record(Game<M> game, M move, double resultForMover) {
        if (!Double.isFinite(resultForMover) || resultForMover < 0.0 || resultForMover > 1.0) {
            throw new IllegalArgumentException("result must be between 0.0 and 1.0");
        }
        String notation = game.describe(move);
        List<Entry> entries = positions.computeIfAbsent(game.hash(), key -> new ArrayList<>());

        for (Entry entry : entries) {
            if (entry.notation.equals(notation)) {
                entry.record(resultForMover);
                return;
            }
        }
        if (entries.size() >= MAX_MOVES_PER_POSITION) {
            throw new IllegalStateException("book position reached the move-count limit");
        }
        Entry entry = new Entry(notation, 0, 0, 0, 0);
        entry.record(resultForMover);
        entries.add(entry);
    }

    /** Records a whole game, from the start position, up to a depth. */
    public <M> void recordGame(Game<M> start, List<M> moves, Player winner, int maximumPly) {
        Game<M> game = start.copy();

        for (int ply = 0; ply < moves.size() && ply < maximumPly; ply++) {
            M move = moves.get(ply);
            if (!game.legalMoves().contains(move)) {
                return;     // the game does not replay; better to store nothing than nonsense
            }
            double result = winner == null ? 0.5 : winner == game.sideToMove() ? 1.0 : 0.0;
            record(game, move, result);
            game.play(move);
        }
    }

    /**
     * Drops moves that have not been played often enough to mean anything.
     *
     * <p>A book built from self-play accumulates a long tail of moves tried once. Keeping them
     * is worse than useless: weighted selection will occasionally choose one, and a move with
     * a single game behind it is indistinguishable from a blunder.
     */
    public int prune(int minimumGames) {
        int removed = 0;
        var iterator = positions.entrySet().iterator();

        while (iterator.hasNext()) {
            var position = iterator.next();
            int before = position.getValue().size();
            position.getValue().removeIf(entry -> entry.games() < minimumGames);
            removed += before - position.getValue().size();

            if (position.getValue().isEmpty()) {
                iterator.remove();
            }
        }
        sortEntries();
        return removed;
    }

    private void sortEntries() {
        Comparator<Entry> order = Comparator
                .comparingDouble(Entry::score).reversed()
                .thenComparing(Comparator.comparingInt(Entry::games).reversed())
                .thenComparing(Entry::notation);
        positions.values().forEach(entries -> entries.sort(order));
    }

    // ------------------------------------------------------------------ persistence

    /**
     * Writes the book as text: one move per line, with a header naming the game.
     *
     * <p>The Zobrist seed goes in the header because the keys are hashes. If those keys ever
     * changed, every line in every book ever written would silently stop matching -- not
     * fail, just never hit -- and the engine would quietly become bookless. Recording the
     * seed turns that into an error message.
     */
    public void save(Path path) throws IOException {
        if (positions.size() > MAX_BOOK_ROWS || moveCount() > MAX_BOOK_ROWS) {
            throw new IOException("opening book exceeds the supported row limit");
        }
        sortEntries();
        StringBuilder text = new StringBuilder();

        text.append("# zugzwang opening book\n");
        text.append("game ").append(gameName).append('\n');
        text.append("zobrist ").append(Long.toHexString(Zobrist.SEED)).append('\n');
        text.append("positions ").append(positions.size()).append('\n');

        positions.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(position -> {
                    for (Entry entry : position.getValue()) {
                        text.append(Long.toHexString(position.getKey())).append(' ')
                            .append(entry.notation).append(' ')
                            .append(entry.weight).append(' ')
                            .append(entry.wins).append(' ')
                            .append(entry.draws).append(' ')
                            .append(entry.losses).append('\n');
                    }
                });

        Files.writeString(path, text.toString(), StandardCharsets.UTF_8);
    }

    public static OpeningBook load(Path path) throws IOException {
        long fileSize = Files.size(path);
        if (fileSize > MAX_FILE_BYTES) {
            throw new IOException(path + " exceeds the 16 MiB opening-book limit");
        }
        String gameName = "unknown";
        OpeningBook book = null;
        boolean sawSeed = false;
        Integer declaredPositions = null;
        int lineNumber = 0;
        int rows = 0;

        try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (lineNumber > MAX_TOTAL_LINES) {
                    throw new IOException(path + " exceeds the opening-book line limit");
                }
                if (line.length() > MAX_LINE_LENGTH) {
                    throw new IOException(path + ":" + lineNumber + " exceeds the line limit");
                }
                String trimmed = line.trim();
                if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                    continue;
                }

                if (trimmed.startsWith("game ")) {
                    if (book != null) {
                        throw new IOException(path + ":" + lineNumber + " repeats the game header");
                    }
                    gameName = trimmed.substring(5).trim();
                    if (gameName.isEmpty() || gameName.length() > 64) {
                        throw new IOException(path + ":" + lineNumber + " has an invalid game name");
                    }
                    book = new OpeningBook(gameName);
                    continue;
                }
                if (trimmed.startsWith("zobrist ")) {
                    if (sawSeed) {
                        throw new IOException(path + ":" + lineNumber + " repeats the Zobrist header");
                    }
                    try {
                        long seed = Long.parseUnsignedLong(trimmed.substring(8).trim(), 16);
                        if (seed != Zobrist.SEED) {
                            throw new IOException(path + " was written with Zobrist seed "
                                    + Long.toHexString(seed) + ", but this build uses "
                                    + Long.toHexString(Zobrist.SEED)
                                    + ". Every key in it would silently fail to match.");
                        }
                        sawSeed = true;
                    } catch (NumberFormatException failure) {
                        throw new IOException(path + ":" + lineNumber + " has an invalid Zobrist seed", failure);
                    }
                    continue;
                }
                if (trimmed.startsWith("positions ")) {
                    try {
                        int count = Integer.parseInt(trimmed.substring(10).trim());
                        if (count < 0 || count > MAX_BOOK_ROWS) {
                            throw new IOException(path + ":" + lineNumber + " has an invalid position count");
                        }
                        declaredPositions = count;
                    } catch (NumberFormatException failure) {
                        throw new IOException(path + ":" + lineNumber + " has an invalid position count", failure);
                    }
                    continue;
                }

                if (++rows > MAX_BOOK_ROWS) {
                    throw new IOException(path + " exceeds the opening-book row limit");
                }
                if (book == null) {
                    throw new IOException(path + ":" + lineNumber + " is missing the game header");
                }
                String[] fields = trimmed.split("\\s+");
                if (fields.length != 6) {
                    throw new IOException(path + ":" + lineNumber + " has a malformed book row");
                }

                try {
                    long key = Long.parseUnsignedLong(fields[0], 16);
                    int weight = Integer.parseInt(fields[2]);
                    int wins = Integer.parseInt(fields[3]);
                    int draws = Integer.parseInt(fields[4]);
                    int losses = Integer.parseInt(fields[5]);
                    long games = (long) wins + draws + losses;
                    if (weight < 1 || wins < 0 || draws < 0 || losses < 0
                            || games < 1 || games > MAX_GAMES_PER_MOVE || weight != games) {
                        throw new IOException(path + ":" + lineNumber + " has invalid book statistics");
                    }
                    List<Entry> entries = book.positions.computeIfAbsent(key, ignored -> new ArrayList<>());
                    if (entries.size() >= MAX_MOVES_PER_POSITION) {
                        throw new IOException(path + ":" + lineNumber + " exceeds the moves-per-position limit");
                    }
                    entries.add(new Entry(fields[1], weight, wins, draws, losses));
                } catch (NumberFormatException failure) {
                    throw new IOException(path + ":" + lineNumber + " has invalid numeric data", failure);
                }
            }
        }

        if (book == null) {
            throw new IOException(path + " has no book in it");
        }
        if (!sawSeed) {
            throw new IOException(path + " is missing its Zobrist seed header");
        }
        if (declaredPositions != null && declaredPositions != book.positionCount()) {
            throw new IOException(path + " position count does not match its entries");
        }
        book.sortEntries();
        return book;
    }

    public String summary() {
        return String.format("%s book: %,d positions, %,d moves", gameName, positionCount(), moveCount());
    }
}
