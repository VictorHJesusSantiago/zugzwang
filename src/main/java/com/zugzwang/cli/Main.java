package com.zugzwang.cli;

import com.zugzwang.book.BookBuilder;
import com.zugzwang.book.BookEngine;
import com.zugzwang.book.OpeningBook;
import com.zugzwang.core.Game;
import com.zugzwang.core.Outcome;
import com.zugzwang.core.Player;
import com.zugzwang.games.chess.Chess;
import com.zugzwang.match.Arena;
import com.zugzwang.match.MatchResult;
import com.zugzwang.search.Engine;
import com.zugzwang.search.RandomEngine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.SearchResult;
import com.zugzwang.search.mcts.MonteCarloTreeSearch;
import com.zugzwang.search.minimax.AlphaBeta;
import com.zugzwang.search.minimax.Minimax;
import com.zugzwang.tablebase.ChessEndgameDomain;
import com.zugzwang.tablebase.RetrogradeSolver;
import com.zugzwang.tablebase.Tablebase;
import com.zugzwang.tablebase.TablebaseDomain;
import com.zugzwang.tablebase.TicTacToeDomain;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * The command line.
 *
 * <p>Deliberately generic: every command takes a game name and works the same way for all of
 * them. {@code zugzwang perft chess} and {@code zugzwang perft checkers} run the same code
 * over different rules, and so do {@code play}, {@code match} and {@code book}. That is the
 * point of the whole project made visible at the top level -- if a command had to special-case
 * a game, the abstraction would not be holding.
 */
public final class Main {

    public static void main(String[] args) {
        System.exit(run(args));
    }

    static int run(String[] args) {
        if (args.length == 0 || args[0].equals("help") || args[0].equals("--help")) {
            usage();
            return args.length == 0 ? 1 : 0;
        }

        Arguments arguments = Arguments.parse(args);
        try {
            return switch (args[0]) {
                case "play" -> play(arguments);
                case "selfplay" -> selfplay(arguments);
                case "match" -> match(arguments);
                case "analyse", "analyze" -> analyse(arguments);
                case "perft" -> perft(arguments);
                case "solve" -> solve(arguments);
                case "book" -> book(arguments);
                case "bench" -> bench(arguments);
                default -> {
                    System.err.println("unknown command '" + args[0] + "'");
                    usage();
                    yield 1;
                }
            };
        } catch (IllegalArgumentException | IllegalStateException failure) {
            System.err.println("error: " + failure.getMessage());
            return 1;
        } catch (IOException failure) {
            System.err.println("error reading or writing a file: " + failure.getMessage());
            return 1;
        }
    }

    // ------------------------------------------------------------------ commands

    private static int play(Arguments arguments) {
        Supplier<Game<Object>> factory = arguments.game();
        Game<Object> game = factory.get();
        Engine<Object> engine = arguments.engine("engine");
        SearchLimits limits = arguments.limits();
        boolean humanFirst = !arguments.flag("second");

        BufferedReader input = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8));

        System.out.println("playing " + game.name() + " against " + engine.name());
        System.out.println("enter a move in the game's own notation, or 'quit'\n");

        while (!game.isTerminal()) {
            System.out.println(game.render());
            boolean humanToMove = (game.sideToMove() == Player.FIRST) == humanFirst;

            if (humanToMove) {
                System.out.print(game.label(game.sideToMove()) + " > ");
                System.out.flush();

                String line;
                try {
                    line = input.readLine();
                } catch (IOException failure) {
                    return 1;
                }
                if (line == null || line.trim().equalsIgnoreCase("quit")) {
                    System.out.println("goodbye");
                    return 0;
                }
                if (line.trim().equalsIgnoreCase("moves")) {
                    System.out.println(listMoves(game));
                    continue;
                }

                Object move = game.parse(line);
                if (move == null) {
                    System.out.println("not a legal move here. 'moves' lists them.");
                    continue;
                }
                game.play(move);
            } else {
                SearchResult<Object> result = engine.search(game, limits);
                System.out.printf("%s plays %s  (%s, depth %d, %,d nodes, %d ms)%n%n",
                        engine.name(), game.describe(result.bestMove()),
                        result.describeScore(), result.depth(), result.nodes(), result.millis());
                game.play(result.bestMove());
            }
        }

        System.out.println(game.render());
        System.out.println("result: " + game.outcome());
        return 0;
    }

    private static int selfplay(Arguments arguments) {
        Supplier<Game<Object>> factory = arguments.game();
        Game<Object> game = factory.get();
        Engine<Object> first = arguments.engine("first");
        Engine<Object> second = arguments.engine("second", "mcts");
        SearchLimits limits = arguments.limits();
        boolean quiet = arguments.flag("quiet");

        System.out.printf("%s: %s (%s) against %s (%s)%n%n", game.name(),
                first.name(), game.label(Player.FIRST),
                second.name(), game.label(Player.SECOND));

        int ply = 0;
        long started = System.nanoTime();

        while (!game.isTerminal() && ply < arguments.integer("max-plies", 500)) {
            Engine<Object> toMove = game.sideToMove() == Player.FIRST ? first : second;
            SearchResult<Object> result = toMove.search(game, limits);

            if (result.bestMove() == null) {
                break;
            }
            if (!quiet) {
                System.out.printf("%3d. %-10s %-8s %s%n", ply + 1,
                        game.label(game.sideToMove()), game.describe(result.bestMove()),
                        result.describeScore());
            }
            game.play(result.bestMove());
            ply++;
        }

        System.out.println();
        System.out.println(game.render());
        System.out.printf("result: %s after %d plies in %.1f s%n",
                game.isTerminal() ? game.outcome() : "unfinished",
                ply, (System.nanoTime() - started) / 1e9);
        return 0;
    }

    private static int match(Arguments arguments) throws IOException {
        Supplier<Game<Object>> factory = arguments.game();
        Engine<Object> first = arguments.engine("first");
        Engine<Object> second = arguments.engine("second", "mcts");
        int games = arguments.integer("games", 20);

        System.out.printf("%s: %s against %s, %d games%n",
                factory.get().name(), first.name(), second.name(), games);

        MatchResult<Object> result = new Arena<>(factory)
                .limits(arguments.limits())
                .openingPlies(arguments.integer("opening-plies", 2))
                .seed(arguments.integer("seed", 1))
                .onProgress(System.out::println)
                .play(first, second, games);

        System.out.println();
        System.out.print(result.summary());
        return 0;
    }

    private static int analyse(Arguments arguments) {
        Game<Object> game = arguments.game().get();
        Engine<Object> engine = arguments.engine("engine");
        SearchLimits limits = arguments.limits();

        System.out.println(game.render());

        if (engine instanceof AlphaBeta<Object> alphaBeta) {
            alphaBeta.onIteration(result -> System.out.printf(
                    "  depth %2d  %10s  %,10d nodes  %5d ms  %s%n",
                    result.depth(), result.describeScore(), result.nodes(), result.millis(),
                    line(game, result.principalVariation())));
        }

        SearchResult<Object> result = engine.search(game, limits);

        System.out.println();
        System.out.printf("best move: %s%n", game.describe(result.bestMove()));
        System.out.printf("score:     %s%n", result.describeScore());
        System.out.printf("searched:  %,d nodes in %d ms (%,d per second)%n",
                result.nodes(), result.millis(), result.nodesPerSecond());
        System.out.printf("line:      %s%n", line(game, result.principalVariation()));
        return 0;
    }

    private static int perft(Arguments arguments) {
        Game<Object> game = arguments.game().get();
        int depth = arguments.integer("depth", 5);

        System.out.println(game.render());
        System.out.println("perft:");

        for (int level = 1; level <= depth; level++) {
            long started = System.nanoTime();
            long nodes = countLeaves(game, level);
            double seconds = (System.nanoTime() - started) / 1e9;

            System.out.printf("  depth %2d  %,15d nodes  %6.2f s  %,d per second%n",
                    level, nodes, seconds, seconds > 0 ? (long) (nodes / seconds) : nodes);
        }
        return 0;
    }

    private static <M> long countLeaves(Game<M> game, int depth) {
        if (depth == 0) {
            return 1;
        }
        List<M> moves = game.legalMoves();
        if (moves.isEmpty()) {
            return 1;
        }
        if (depth == 1) {
            return moves.size();
        }

        long total = 0;
        for (M move : moves) {
            game.play(move);
            total += countLeaves(game, depth - 1);
            game.undo();
        }
        return total;
    }

    private static int solve(Arguments arguments) throws IOException {
        String which = arguments.positional(1, "tictactoe");
        TablebaseDomain<?> domain = switch (which.toLowerCase()) {
            case "tictactoe", "ttt" -> new TicTacToeDomain();
            case "kqk" -> ChessEndgameDomain.queen();
            case "krk" -> ChessEndgameDomain.rook();
            case "kbk" -> new ChessEndgameDomain(Chess.BISHOP);
            case "knk" -> new ChessEndgameDomain(Chess.KNIGHT);
            default -> throw new IllegalArgumentException(
                    "unknown endgame '" + which + "'; try tictactoe, kqk, krk, kbk or knk");
        };

        Tablebase table = new RetrogradeSolver().onProgress(System.out::println).solve(domain);
        showHardestWin(table, domain);

        String out = arguments.text("out", null);
        if (out != null) {
            table.save(Path.of(out));
            System.out.println("written to " + out);
        }
        return 0;
    }

    /** Prints the position that takes longest to win, and the whole winning line. */
    private static <M> void showHardestWin(Tablebase table, TablebaseDomain<M> domain) {
        int hardest = table.hardestWin();
        if (hardest < 0) {
            System.out.println("\nno position in this endgame can be won.");
            return;
        }

        Game<M> game = domain.position(hardest);
        System.out.printf("%nthe longest win, %d plies:%n%n%s%n", table.distanceAt(hardest),
                game.render());

        StringBuilder line = new StringBuilder("  ");
        int played = 0;
        while (!game.isTerminal() && played < 200) {
            M move = RetrogradeSolver.bestMove(table, domain, game);
            if (move == null) {
                break;
            }
            line.append(game.describe(move)).append(' ');
            game.play(move);
            played++;
        }
        System.out.println(line.toString().trim());
        System.out.println("  " + game.outcome());
    }

    private static int book(Arguments arguments) throws IOException {
        Supplier<Game<Object>> factory = arguments.game();
        Engine<Object> engine = arguments.engine("engine");
        int games = arguments.integer("games", 50);
        String out = arguments.text("out", factory.get().name() + ".book");

        System.out.printf("building a %s book from %d self-play games%n",
                factory.get().name(), games);

        OpeningBook built = new BookBuilder<>(factory, engine, arguments.integer("seed", 7))
                .limits(arguments.limits())
                .randomPlies(arguments.integer("random-plies", 4))
                .candidateWidth(arguments.integer("width", 3))
                .bookDepth(arguments.integer("book-depth", 12))
                .onProgress(System.out::println)
                .build(games);

        int pruned = built.prune(arguments.integer("min-games", 2));
        System.out.printf("pruned %,d moves played too rarely to mean anything%n", pruned);
        System.out.println(built.summary());

        built.save(Path.of(out));
        System.out.println("written to " + out);

        showBookLine(factory.get(), built);
        return 0;
    }

    private static <M> void showBookLine(Game<M> game, OpeningBook book) {
        System.out.println("\nthe book's main line:");
        for (int ply = 0; ply < 12 && !game.isTerminal(); ply++) {
            List<OpeningBook.Entry> entries = book.entriesFor(game);
            if (entries.isEmpty()) {
                break;
            }
            OpeningBook.Entry entry = entries.get(0);
            System.out.printf("  %2d. %-8s %s%n", ply + 1, entry.notation(), entry);

            M move = game.parse(entry.notation());
            if (move == null) {
                break;
            }
            game.play(move);
        }
    }

    private static int bench(Arguments arguments) {
        System.out.println("zugzwang benchmark\n");

        for (String name : Games.NAMES) {
            Game<Object> game = Games.factory(name).get();
            long started = System.nanoTime();
            long nodes = countLeaves(game, name.equals("go") ? 3 : 4);
            double seconds = (System.nanoTime() - started) / 1e9;

            System.out.printf("  %-10s move generation  %,12d positions  %6.2f s%n",
                    name, nodes, seconds);
        }

        System.out.println();
        for (String name : Games.NAMES) {
            Game<Object> game = Games.factory(name).get();

            AlphaBeta<Object> alphaBeta = new AlphaBeta<>();
            SearchResult<Object> search = alphaBeta.search(game, SearchLimits.time(1000));

            MonteCarloTreeSearch<Object> mcts = new MonteCarloTreeSearch<>();
            SearchResult<Object> playouts = mcts.search(game, SearchLimits.time(1000));

            System.out.printf("  %-10s alpha-beta depth %-3d %,10d nodes/s   |   "
                            + "mcts %,8d playouts/s%n",
                    name, search.depth(), search.nodesPerSecond(), playouts.nodesPerSecond());
        }
        return 0;
    }

    // ------------------------------------------------------------------ helpers

    private static <M> String line(Game<M> game, List<M> moves) {
        if (moves.isEmpty()) {
            return "(none)";
        }
        Game<M> replay = game.copy();
        StringBuilder text = new StringBuilder();
        int played = 0;

        for (M move : moves) {
            if (replay.isTerminal() || !replay.legalMoves().contains(move)) {
                break;
            }
            text.append(replay.describe(move)).append(' ');
            replay.play(move);
            played++;
        }
        for (int i = 0; i < played; i++) {
            replay.undo();
        }
        return text.toString().trim();
    }

    private static <M> String listMoves(Game<M> game) {
        StringBuilder text = new StringBuilder("  ");
        for (M move : game.legalMoves()) {
            text.append(game.describe(move)).append(' ');
        }
        return text.toString().trim();
    }

    private static void usage() {
        System.out.println("""
            zugzwang -- a general game playing engine

            usage: zugzwang <command> [options]

            commands:
              play <game>        play against an engine at the terminal
              selfplay <game>    watch two engines play a game out
              match <game>       run a match and report the Elo difference
              analyse <game>     search a position and print the line
              perft <game>       count the move tree, level by level
              solve <endgame>    build a tablebase: tictactoe, kqk, krk, kbk, knk
              book <game>        build an opening book from self-play
              bench              measure move generation and search speed

            games:
              chess [fen]        checkers      othello
              go [size] [komi]   tictactoe

            options:
              --engine <spec>    the engine to use, default alphabeta
              --first <spec>     the engine moving first
              --second <spec>    the engine moving second, default mcts
              --depth <n>        alpha-beta, minimax, or perft depth
              --nodes <n>        node or playout budget
              --ms <n>           milliseconds per move
              --games <n>        games in a match, or self-play games for a book
              --book <file>      play the opening from a book
              --tablebase <file> probe a tablebase before searching
              --out <file>       where to write a book or a tablebase
              --seed <n>         make a random choice reproducible
              --quiet            print less

            engine specs:
              alphabeta          iterative deepening with a transposition table
              mcts               Monte Carlo tree search with RAVE and proof propagation
              mcts-plain         the same without RAVE
              minimax            unpruned, for comparison; very slow
              random             the baseline

            examples:
              zugzwang perft chess --depth 5
              zugzwang analyse chess "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1" --ms 3000
              zugzwang solve krk
              zugzwang match othello --first alphabeta --second mcts --games 40 --ms 200
              zugzwang play go 9 --engine mcts --ms 1000
            """);
    }

    /** Parses {@code --name value} pairs and the positional arguments before them. */
    private record Arguments(List<String> positionals, Map<String, String> options) {

        static Arguments parse(String[] args) {
            List<String> positionals = new ArrayList<>();
            Map<String, String> options = new HashMap<>();

            for (int i = 0; i < args.length; i++) {
                String argument = args[i];
                if (!argument.startsWith("--")) {
                    positionals.add(argument);
                    continue;
                }
                String key = argument.substring(2);
                boolean hasValue = i + 1 < args.length && !args[i + 1].startsWith("--");
                options.put(key, hasValue ? args[++i] : "true");
            }
            return new Arguments(positionals, options);
        }

        String positional(int index, String fallback) {
            return index < positionals.size() ? positionals.get(index) : fallback;
        }

        boolean flag(String name) {
            return "true".equals(options.get(name));
        }

        String text(String name, String fallback) {
            return options.getOrDefault(name, fallback);
        }

        int integer(String name, int fallback) {
            String value = options.get(name);
            return value == null ? fallback : Integer.parseInt(value);
        }

        Supplier<Game<Object>> game() {
            String name = positional(1, "chess");
            List<String> extras = positionals.size() > 2
                    ? positionals.subList(2, positionals.size()) : List.of();
            return Games.factory(name, extras);
        }

        SearchLimits limits() {
            int depth = integer("depth", 0);
            int nodes = integer("nodes", 0);
            int millis = integer("ms", 0);

            if (depth == 0 && nodes == 0 && millis == 0) {
                // A default that finishes: a second per move is enough to look competent at
                // every game here, and short enough that a forty-game match is not an evening.
                millis = 1000;
            }
            return new SearchLimits(depth, nodes, millis);
        }

        Engine<Object> engine(String option) {
            return engine(option, "alphabeta");
        }

        Engine<Object> engine(String option, String fallback) {
            String spec = text(option, text("engine", fallback));
            Engine<Object> base = switch (spec.toLowerCase()) {
                case "alphabeta", "ab" -> new AlphaBeta<>();
                case "mcts", "uct" -> new MonteCarloTreeSearch<>();
                case "mcts-plain" -> {
                    var options = new MonteCarloTreeSearch.Options();
                    options.rave = false;
                    yield new MonteCarloTreeSearch<>(options);
                }
                case "minimax" -> new Minimax<>();
                case "random" -> new RandomEngine<>(integer("seed", 0));
                default -> throw new IllegalArgumentException("unknown engine '" + spec + "'");
            };

            String bookFile = text("book", null);
            if (bookFile != null) {
                try {
                    OpeningBook book = OpeningBook.load(Path.of(bookFile));
                    System.out.println(book.summary());
                    base = new BookEngine<>(book, base, true, integer("seed", 1));
                } catch (IOException failure) {
                    throw new IllegalArgumentException(
                            "could not read the book: " + failure.getMessage());
                }
            }
            return base;
        }
    }
}
