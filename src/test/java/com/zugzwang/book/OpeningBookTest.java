package com.zugzwang.book;

import com.zugzwang.core.Game;
import com.zugzwang.core.Player;
import com.zugzwang.games.othello.Othello;
import com.zugzwang.games.tictactoe.TicTacToe;
import com.zugzwang.search.Engine;
import com.zugzwang.search.SearchLimits;
import com.zugzwang.search.minimax.AlphaBeta;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OpeningBookTest {

    @Nested
    @DisplayName("recording and lookup")
    class Recording {

        @Test
        @DisplayName("a recorded move is found again in the same position")
        void whatGoesInComesOut() {
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            book.record(game, 4, 1.0);
            assertEquals(1, book.positionCount());

            Integer move = book.bestMove(game, 1);
            assertEquals(4, move, "the centre was recorded and should come back");
        }

        @Test
        @DisplayName("a position that was never recorded is not in the book")
        void unknownPositionsReturnNothing() {
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();
            book.record(game, 4, 1.0);

            game.play(4);
            assertNull(book.bestMove(game, 1));
            assertTrue(book.entriesFor(game).isEmpty());
        }

        @Test
        @DisplayName("results accumulate into a record, with draws worth half")
        void statisticsAccumulate() {
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            book.record(game, 0, 1.0);
            book.record(game, 0, 0.0);
            book.record(game, 0, 0.5);

            OpeningBook.Entry entry = book.entriesFor(game).get(0);
            assertEquals(3, entry.games());
            assertEquals(0.5, entry.score(), 1e-9,
                    "one win, one loss and one draw is exactly even");
        }

        @Test
        @DisplayName("a move stored for one position is never offered in another")
        void notationIsCheckedAgainstTheRealPosition() {
            // The book is keyed by hash, and a hash can collide. It is also a text file that
            // somebody may have edited. Either way, a stored move that is not legal here must
            // be discarded rather than played -- the book is a suggestion, not an authority.
            OpeningBook book = new OpeningBook("othello");
            Othello game = new Othello();

            book.record(game, game.parse("d3"), 1.0);
            game.play(game.parse("c4"));
            game.play(game.parse("c3"));

            for (OpeningBook.Entry entry : book.entriesFor(game)) {
                Integer move = game.parse(entry.notation());
                if (move != null) {
                    assertTrue(game.legalMoves().contains(move));
                }
            }
        }

        @Test
        @DisplayName("a whole game is recorded from the mover's point of view each ply")
        void recordingAGameFlipsPerspectiveEveryMove() {
            // The result belongs to whoever was to move. Recording the winner's result against
            // every move in the game, including the loser's, builds a book that recommends the
            // losing side's moves just as confidently.
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe start = new TicTacToe();

            book.recordGame(start, List.of(0, 3, 1, 4, 2), Player.FIRST, 10);

            TicTacToe game = new TicTacToe();
            assertEquals(1.0, book.entriesFor(game).get(0).score(),
                    "X moved first and won, so X's first move scores a full point");

            game.play(0);
            assertEquals(0.0, book.entriesFor(game).get(0).score(),
                    "O replied and lost, so O's move scores nothing");
        }

        @Test
        @DisplayName("a game that does not replay is not recorded at all")
        void illegalLinesAreRefused() {
            OpeningBook book = new OpeningBook("tictactoe");
            book.recordGame(new TicTacToe(), List.of(0, 0, 1), Player.FIRST, 10);

            assertEquals(1, book.positionCount(),
                    "the first move is fine; the second repeats a taken square and everything "
                            + "from there is discarded");
        }
    }

    @Nested
    @DisplayName("pruning")
    class Pruning {

        @Test
        @DisplayName("moves played once are dropped")
        void thinEvidenceIsRemoved() {
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            for (int i = 0; i < 5; i++) {
                book.record(game, 4, 1.0);
            }
            book.record(game, 0, 1.0);

            assertEquals(2, book.entriesFor(game).size());
            assertEquals(1, book.prune(2));
            assertEquals(1, book.entriesFor(game).size(),
                    "a move with one game behind it is indistinguishable from a blunder");
        }

        @Test
        @DisplayName("a position left with no moves disappears entirely")
        void emptyPositionsAreRemoved() {
            OpeningBook book = new OpeningBook("tictactoe");
            book.record(new TicTacToe(), 4, 1.0);

            book.prune(5);
            assertEquals(0, book.positionCount());
        }
    }

    @Nested
    @DisplayName("selection")
    class Selection {

        @Test
        @DisplayName("weighted choice spreads across the moves it knows")
        void randomSelectionVaries() {
            // The reason weighted selection exists: without it two deterministic engines play
            // one game repeatedly, and a hundred-game match measures nothing at all.
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            for (int move : new int[] {0, 2, 4, 6, 8}) {
                for (int i = 0; i < 10; i++) {
                    book.record(game, move, 0.5);
                }
            }

            Set<Integer> chosen = new HashSet<>();
            Random random = new Random(3);
            for (int i = 0; i < 200; i++) {
                chosen.add(book.randomMove(game, random));
            }

            assertEquals(5, chosen.size(),
                    "all five equally weighted moves should turn up, but only " + chosen.size()
                            + " did");
        }

        @Test
        @DisplayName("the best move is the best scoring one with enough games")
        void bestMoveIgnoresFlukes() {
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            book.record(game, 0, 1.0);                     // one game, won: a 100% move
            for (int i = 0; i < 20; i++) {
                book.record(game, 4, i < 15 ? 1.0 : 0.0);  // twenty games, 75%
            }

            assertEquals(4, book.bestMove(game, 5),
                    "a single won game is not a hundred percent; it is one game");
        }
    }

    @Nested
    @DisplayName("the file")
    class Storage {

        @Test
        @DisplayName("a book survives a round trip")
        void roundTrip(@TempDir Path directory) throws IOException {
            OpeningBook original = new OpeningBook("tictactoe");
            TicTacToe game = new TicTacToe();

            book(original, game, 4, 12, 6, 2);
            book(original, game, 0, 3, 1, 5);

            Path file = directory.resolve("ttt.book");
            original.save(file);
            OpeningBook reloaded = OpeningBook.load(file);

            assertEquals(original.gameName(), reloaded.gameName());
            assertEquals(original.positionCount(), reloaded.positionCount());
            assertEquals(original.moveCount(), reloaded.moveCount());

            List<OpeningBook.Entry> before = original.entriesFor(game);
            List<OpeningBook.Entry> after = reloaded.entriesFor(game);
            assertEquals(before.size(), after.size());

            for (int i = 0; i < before.size(); i++) {
                assertEquals(before.get(i).notation(), after.get(i).notation());
                assertEquals(before.get(i).games(), after.get(i).games());
                assertEquals(before.get(i).score(), after.get(i).score(), 1e-9);
            }
        }

        @Test
        @DisplayName("the file is readable text, not an opaque blob")
        void theFormatIsLegible(@TempDir Path directory) throws IOException {
            OpeningBook original = new OpeningBook("othello");
            Othello game = new Othello();
            original.record(game, game.parse("d3"), 1.0);

            Path file = directory.resolve("othello.book");
            original.save(file);
            String text = Files.readString(file);

            assertTrue(text.contains("game othello"), "the header should name the game");
            assertTrue(text.contains("zobrist"), "and the key seed");
            assertTrue(text.contains("d3"),
                    "moves are stored in the game's own notation, so the file can be read "
                            + "and corrected by hand:\n" + text);
        }

        @Test
        @DisplayName("a book written with different hash keys is refused")
        void mismatchedKeysAreCaught(@TempDir Path directory) throws IOException {
            // Every key in such a book would silently fail to match, and the engine would
            // quietly play without a book while believing it had one. An error is much better.
            Path file = directory.resolve("foreign.book");
            Files.writeString(file, """
                # zugzwang opening book
                game othello
                zobrist deadbeefdeadbeef
                positions 1
                1234 d3 1 1 0 0
                """);

            IOException failure = assertThrows(IOException.class, () -> OpeningBook.load(file));
            assertTrue(failure.getMessage().contains("silently"),
                    "the message should explain the consequence: " + failure.getMessage());
        }
    }

    @Nested
    @DisplayName("building and playing from a book")
    class Building {

        @Test
        @DisplayName("self-play produces a book with several lines in it")
        void selfPlayBuildsABook() {
            Engine<Integer> engine = new AlphaBeta<>();
            OpeningBook built = new BookBuilder<Integer>(Othello::new, engine, 5)
                    .limits(SearchLimits.nodes(600))
                    .randomPlies(3)
                    .candidateWidth(3)
                    .bookDepth(8)
                    .build(12);

            assertTrue(built.positionCount() > 5,
                    "twelve games with randomised openings should reach more than five "
                            + "distinct positions, not " + built.positionCount());

            Othello opening = new Othello();
            assertTrue(built.entriesFor(opening).size() > 1,
                    "the opening position should have more than one move recorded, or the "
                            + "randomisation is not working");
        }

        @Test
        @DisplayName("a book engine plays book moves and then searches")
        void theBookRunsOutAndTheSearchTakesOver() {
            OpeningBook book = new OpeningBook("othello");
            Othello game = new Othello();
            book.record(game, game.parse("d3"), 1.0);

            BookEngine<Integer> engine = new BookEngine<>(book, new AlphaBeta<>(), false, 1);

            assertEquals(game.parse("d3"),
                    engine.bestMove(game, SearchLimits.nodes(100)),
                    "the first move is in the book");
            assertEquals(1, engine.bookMoves());

            game.play(game.parse("d3"));
            assertNotNull(engine.bestMove(game, SearchLimits.nodes(500)),
                    "the second is not, and the search must take over");
            assertEquals(1, engine.bookMoves(), "and the count does not go up");
        }

        @Test
        @DisplayName("once out of book, a later transposition does not put it back in")
        void leavingTheBookIsPermanent() {
            // A middlegame position can transpose into a recorded opening position. Playing
            // the book move there means playing an opening move in a middlegame -- legal,
            // backed by statistics about a different position, and a blunder.
            OpeningBook book = new OpeningBook("tictactoe");
            TicTacToe start = new TicTacToe();
            book.record(start, 4, 1.0);

            BookEngine<Integer> engine = new BookEngine<>(book, new AlphaBeta<>(), false, 1);

            TicTacToe elsewhere = new TicTacToe();
            elsewhere.play(0);
            engine.bestMove(elsewhere, SearchLimits.depth(9));
            assertTrue(!engine.inBook(), "that position was not in the book");

            engine.bestMove(start, SearchLimits.depth(9));
            assertEquals(0, engine.bookMoves(),
                    "even back at a book position, the engine stays out of book");
        }
    }

    private static void book(OpeningBook book, Game<Integer> game, int move,
                             int wins, int draws, int losses) {
        for (int i = 0; i < wins; i++) {
            book.record(game, move, 1.0);
        }
        for (int i = 0; i < draws; i++) {
            book.record(game, move, 0.5);
        }
        for (int i = 0; i < losses; i++) {
            book.record(game, move, 0.0);
        }
    }
}
