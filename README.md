# zugzwang

A general game playing engine. One abstract game interface; chess, English draughts, Othello,
Go and tic-tac-toe implementing it; and every algorithm written once, against the interface
and nothing else — alpha-beta with the full modern scaffolding, Monte Carlo tree search with
RAVE and proof propagation, opening books, and endgame tablebases built by retrograde
analysis.

Adding a game makes it playable by every algorithm here. Not adapted to — playable by, with no
new code anywhere.

```
$ zugzwang solve krk
solving KRK (524288 indices, white holds the r)
  399,112 legal positions, 284 already over, 4,469,208 moves
  ...
  KRK: 399,112 legal positions -- 175,168 won, 201,700 lost, 22,244 drawn (longest win 31 plies)

the longest win, 31 plies:

8  . . . . . . . . 8
3  . . k . . . . . 3
2  . R . . . . . . 2
1  K . . . . . . . 1

  Kb1 Kd4 Kc2 Kc4 Rb1 Kd4 Re1 Kc4 Rd1 Kb4 Rd4+ Kb5 Kb3 Kc5 Kc3 Kb5 Rc4 Ka5
  Rb4 Ka6 Kb3 Ka5 Kc4 Ka6 Kc5 Ka5 Rd4 Ka6 Rd7 Ka5 Ra7#
```

Thirty-one plies, mate on the last one. Sixteen moves is the published maximum for king and
rook against king, and it is not a number this can arrive at by luck: it falls out of solving
four hundred thousand positions correctly. King and queen comes out at ten moves, also
correct.

## Running it

```bash
mvn package
java -jar target/zugzwang.jar bench
```

Every command takes a game name and runs the same code for all of them:

```bash
zugzwang perft chess --depth 5          # count the move tree, level by level
zugzwang perft go 9 --depth 3           # the same command, entirely different rules
zugzwang play go 9 --engine mcts        # play at the terminal
zugzwang selfplay othello               # watch two engines play it out
zugzwang match checkers --games 40      # a match, with an Elo estimate and an error bar
zugzwang analyse chess "<fen>" --ms 3000
zugzwang solve krk                      # build a tablebase: tictactoe, kqk, krk, kbk, knk
zugzwang book othello --games 200       # build an opening book from self-play
```

Java 21, Maven, no dependencies outside JUnit.

## Two searches, because neither one wins

The engine carries alpha-beta and Monte Carlo tree search, and it is not indecision. They fail
in opposite situations, and which of them is better is a property of the game rather than of
the code:

| | alpha-beta | Monte Carlo tree search |
| --- | --- | --- |
| needs | a good evaluation function | nothing but the rules |
| gives | exact values, proofs, mate distances | statistics that converge |
| wins at | chess, draughts, Othello | Go |

There is a test that demonstrates the reversal directly: the same two engines with the same
budget, played against each other at Othello and then at Go. Alpha-beta wins the first
comfortably and loses the second just as comfortably. The Go evaluation here is the area
score, which says nothing whatever about whether a group will live — the only question in Go
that matters — so a six-ply search of a meaningless number does worse than playing the
position out at random and counting. That is the whole reason Monte Carlo methods exist.

### Alpha-beta — `search/minimax/`

Iterative deepening, transposition table, killer moves, history heuristic, principal variation
search, late move reductions, aspiration windows, check extensions, quiescence and null-move
pruning.

Every one of those is a heuristic that changes which nodes are visited, and every one of them
can be wrong. Alpha-beta itself cannot: it returns exactly what unpruned minimax returns. That
distinction is the whole basis of the tests here — there is a deliberately naive `Minimax`
class kept alongside, and alpha-beta is checked against it on thousands of positions at every
depth. **A speedup that changes the answer is not a speedup.** It is a bug that only ever
surfaces as slightly worse play.

The null-move pruning is what the project is named after. It reasons that a player who can
skip their turn entirely and still be winning will be at least as well off after a real move —
and that reasoning fails precisely in zugzwang, where every available move makes things worse
and passing would be a relief. So a game has to say when it believes passing is safe, and
chess says so only when the side to move is not in check and still has a piece.

### Monte Carlo tree search — `search/mcts/`

UCT with RAVE and the solver extension, running on a single game object with make and unmake
rather than copying positions.

Each node stores the value of the player who *moved into* it, not of the player to move there.
That sentence is the algorithm's entire sign convention and getting it backwards is the classic
way to write this wrong — the search then reliably selects its worst move.

## What the tests are for

219 tests, and most of them exist to catch a specific failure that would otherwise be silent.

**Perft** is the move generator test. It counts the leaves of the move tree at a fixed depth
and compares against published totals, so every rule is folded into a single number with
nowhere to hide. All six standard chess positions pass, including Kiwipete and the two built
specifically to break castling and promotion handling. Draughts matches its published counts
to depth eight, Othello to depth eight.

**`GameContract`** is a set of properties every game must satisfy, run against all five. The
one that earns its place repeatedly is that undo must restore the position *exactly*, hash
included. Make/unmake is an optimisation, and a game that restores 99% of its state passes
every casual test — the board looks right, the moves are legal, the game plays. What it
corrupts is the search, thousands of nodes deep, as an engine that occasionally prefers a
losing move for no reason anybody can reproduce.

**The tablebase is checked against the search.** Tic-tac-toe is solved two completely
different ways — backwards from every terminal position, and by exhaustive alpha-beta — and
the two must agree on all five thousand positions, values *and* distances. Both claim to be
exact, so a disagreement means one of them is wrong.

## Four bugs worth writing down

**The tablebase inflated every distance.** The backward induction updated its arrays in place,
so a position processed late in a sweep read children that had been resolved moments earlier
in the same sweep — no longer comparing children that all belonged to earlier distances. Won,
lost and drawn all came out correct. Only the distances were wrong, which is exactly the sort
of error that looks like it works. King and queen against king reported a win in 43 plies where
the true maximum is 19. Holding results back and committing them at the end of each sweep fixed
it, and both endgames then landed on their published numbers.

**Monte Carlo search spent four million playouts growing a fifty-node tree.** A node was proved
only when all of its children were proved — the obvious way to write it, and a deadlock: the
parent had a winning move, the selection formula returned that proven child on every single
iteration, the descent stopped there and expanded nothing, so the remaining children were never
explored and the node was never proved. One proven win settles a node on its own. With that,
the same position was solved outright in 46 playouts.

**Alpha-beta reported a forced mate as a draw.** It had a shortcut: with only one legal move,
return it without searching. Reasonable for choosing a move, and it fabricated a score of zero
for positions that were mate in one. The score is not a decoration — the arena reads it, the
book weights moves by it. The shortcut is gone. I had noticed the symptom earlier and worked
around it in a test rather than questioning it, which is its own lesson.

**Go captured the wrong group.** Every flood fill shared one four-element neighbour buffer with
the loop that called it, so the inner call rewrote the list the outer loop was still reading.

## Layout

```
core/         Game, Player, Outcome, Zobrist -- the whole abstraction, four files
games/        chess, checkers, othello, go, tictactoe
search/       minimax/ (alpha-beta, transposition table), mcts/, Engine, Tactical
tablebase/    retrograde solver, domains, storage, a probing engine
book/         opening book, builder, engine
match/        arena, Elo with error bars
cli/          one command set, five games
```

48 files, about 11,900 lines including tests.

## What is not here

King and pawn against king has no tablebase, and the reason is instructive: the domain is not
*closed*. The pawn promotes and the position becomes king and queen against king, which is a
different set of indices entirely. Solving it properly means solving both and having the first
consult the second.

A solver pointed at an unclosed domain does not complain. It treats the escaping positions as
unreachable and returns confident, invented answers — so this one refuses to continue when it
finds one, and there is a test that builds a leaking domain on purpose to watch the guard fire.
