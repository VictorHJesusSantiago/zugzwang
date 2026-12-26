# Security and Architecture Audit

Audit date: 2026-12-03  
Initial scope: project files outside `.git`. See the individual review below for the 2026-12-07 coverage and findings.

## Architecture

```text
LANGUAGE:       Java 21, XML, Markdown, YAML
RUNTIME:        JVM 21; Maven; GitHub Actions
FRAMEWORK:      JUnit 5 for tests; no application framework
ARCHITECTURE:   Local general-game engine with game, search, knowledge, and CLI packages
PERSISTENCE:    UTF-8 opening-book files and gzip-compressed tablebase files
ASYNC MODEL:    Synchronous CLI and search; CI jobs run in GitHub Actions
TEST SETUP:     14 JUnit test files across games, search, books, matches, and tablebases
FRONTEND:       N/A
MESSAGING:      N/A
ML/DATA:        N/A
ACTIVE DOMAINS: 1, 2, 3, 5, 6, 8, 11, 13, 15, 16, 17, 18
```

The engine exposes a generic mutable `Game<M>` contract and applies multiple search algorithms to five games. It has no network listener, credential store, database, or server API. The CLI accepts game options and optional local files; the CI workflow runs the Java verification and dependency scan.

## Audit Summary

| Domain | CRITICAL | HIGH | MEDIUM | LOW | NIT | Status |
|---|---:|---:|---:|---:|---:|---|
| 1. Coding Principles & Smells | 0 | 0 | 0 | 0 | 0 | Audited |
| 2. SOLID, GRASP & OOP | 0 | 0 | 0 | 0 | 0 | Audited |
| 3. Functional Programming | 0 | 0 | 0 | 0 | 0 | Audited |
| 4. Refactoring | 0 | 0 | 0 | 0 | 0 | N/A |
| 5. Package & Component Principles | 0 | 0 | 0 | 0 | 0 | Audited |
| 6. Design Patterns (GoF) | 0 | 0 | 0 | 0 | 0 | Audited |
| 7. Concurrency Patterns & PoEAA | 0 | 0 | 0 | 0 | 0 | N/A |
| 8. Architecture Principles/Styles | 0 | 0 | 0 | 0 | 0 | Audited |
| 9. DDD Strategic & Tactical | 0 | 0 | 0 | 0 | 0 | N/A |
| 10. Enterprise Integration | 0 | 0 | 0 | 0 | 0 | N/A |
| 11. API Design | 0 | 0 | 0 | 0 | 0 | Audited |
| 12. Database Principles | 0 | 0 | 0 | 0 | 0 | N/A |
| 13. Security & OWASP | 0 | 0 | 1 | 0 | 0 | Audited |
| 14. Auth, AuthZ & Cryptography | 0 | 0 | 0 | 0 | 0 | N/A |
| 15. Performance & Scalability | 0 | 0 | 0 | 1 | 0 | Audited |
| 16. Concurrency & Parallelism | 0 | 0 | 0 | 1 | 0 | Audited |
| 17. Testing Principles | 0 | 0 | 0 | 1 | 0 | Audited |
| 18. DevOps, SRE, 12-Factor, µSvc | 0 | 0 | 0 | 1 | 0 | Audited |
| 19. Frontend, Web Perf & A11y | 0 | 0 | 0 | 0 | 0 | N/A |
| 20. Observability, Data & ML | 0 | 0 | 0 | 0 | 0 | N/A |
| **TOTAL** | **0** | **0** | **1** | **4** | **0** | **GOOD** |

### Fixed in this audit

- Opening-book loading now caps file size, line length, total lines, and rows; requires its game and Zobrist headers; and rejects malformed rows and inconsistent or excessive statistics.
- Tablebase loading now caps compressed file size and entry count, then validates the name, status values, distances, and trailing decompressed data before returning a table.
- Retrograde solving rejects oversized domains and graphs before allocating the full edge array.
- Negative or excessive search depths now fail fast; Go rejects non-finite komi values.
- Opening-book query results are immutable copies, weighted selection uses a `long` total, and recorded results are restricted to the valid 0.0–1.0 interval.
- Pinned CI checkout and Java setup actions to verified full commit SHAs; pinned OWASP dependency-check Maven to 13.0.0.
- Corrected the English, Portuguese, and Spanish security descriptions that incorrectly claimed there was no file persistence or file input.

### Remaining Backlog

1. `.book` and `.tb` files have structural validation but no signatures. A valid-looking tablebase can still contain incorrect solved values, and a book can encode poor but legal moves. Only use files from a trusted source or verify their provenance separately. — Security — MEDIUM — effort M
2. The retrograde solver is bounded, but a custom domain close to the 2,000,000-position or 20,000,000-edge limit can still require substantial heap memory. — Performance — LOW — effort S
3. `Game`, search engines, and book-building state are mutable and are not thread-safe; callers must not share one instance across concurrent searches. — Concurrency — LOW — effort S
4. The existing JUnit suite covers core rules and algorithms, but this audit did not add or run regression tests for the new malformed-file and resource-limit cases. — Testing — LOW — effort S
5. CI pins actions and the dependency-check plugin, but still relies on the `ubuntu-latest` image and its installed Maven version. — DevOps — LOW — effort S

### Three things this codebase does well

1. Search algorithms depend on a small game contract rather than game-specific implementations.
2. Game state has explicit play/undo behavior and broad rule-oriented tests.
3. File formats are human-readable where practical, versioned where binary, and now have explicit resource bounds.

### Top systemic risk

The main trust boundary is local book and tablebase input. Bounds and structural checks prevent oversized or malformed files from being used, but they cannot prove that a syntactically valid file describes correct game theory. Shared or downloaded tables should have independently verified provenance.

### Architecture health

**GOOD** — The engine has a small local runtime, no network service or credential boundary, and no open CRITICAL/HIGH findings in this static review; one MEDIUM trust issue and four LOW operational limits remain.

## Verification limits of the initial review

This was a static review. Tests, Maven builds, and GitHub Actions were not run. The 238 `target/` files were classified by size and SHA-256 only; their compiled or report contents were not reviewed.

## Individual review on 2026-12-07

Reviewed all 55 first-party files to EOF, alongside this audit report. The [coverage index](docs/AUDIT_FILE_COVERAGE.tsv) records each path and its disposition. It also records individual content checks on 61 Surefire XML reports, 61 Surefire text reports and 5 Maven metadata files. Their recorded checksums match the existing inventory. The 110 class files and one project JAR were classified by metadata and SHA-256. The repository declares JUnit as a test dependency and has no vendored dependency tree or separately inventoried cache files.

- **HIGH, fixed in code.** The minimax engine ignored the time and node limits, including the CLI's default one second budget. Budgeted searches now return the last fully searched depth, or a legal fallback when that budget expires before the first depth completes. Each recursive branch undoes its moves when the search stops. Depth-only searches still visit the requested depth directly.
- **HIGH, fixed in code.** A fixed depth without a time or playout budget left Monte Carlo search running indefinitely if it never proved the root. It now defaults to one second in that case. The CLI and API descriptions explain which search engines use depth.
- **MEDIUM, open.** The CLI advertises `--tablebase` but does not construct a `TablebaseEngine`. Wiring the option requires selecting the matching domain and rejecting incompatible files, or removing the option from the CLI help and guides.
- **MEDIUM, open.** `analyse` passes a null best move to `game.describe` for some terminal positions. Print the terminal outcome and omit move formatting when the result has no best move.
- **LOW, open.** `BookEngine` reports the score of the top book entry when weighted selection chooses a different move. Resolve the selected move's notation and find its entry before reporting the score.
- **LOW, open.** The Elo error estimate treats games in shared-opening pairs as independent. Estimate the interval from paired results before presenting it as evidence of a strength difference.
- **MEDIUM, open.** Go's search hash omits both the positions seen under superko and consecutive passes. Equal stone layouts and turns can offer different legal moves and later outcomes. Add a separate history-aware key for cached search results, with pass count and repetition history. Keep the opening-book key compatible until the format is versioned.
- **MEDIUM, open.** Alpha-beta samples both budgets at every 1,024 nodes, so smaller node budgets can be exceeded by hundreds of evaluations. Gate the node limit at every visit and sample elapsed time separately using subtraction rather than an absolute deadline.
- **LOW, open.** MCTS's RAVE offset uses depth from the original tree root. After `advance`, calculate the offset from the current root (`node.depth - root.depth`) to align it with the current playout.
- **MEDIUM, open.** `Chess.loadFen` mutates the position before finishing validation. An invalid rank or en passant field can throw after replacing parts of the existing board, and an absent castling rook can be treated as present if the FEN flags claim it. Parse into local values, require eight ranks of eight squares, validate the mover, clocks, and special-move fields, then publish the board and clear history together.
- **MEDIUM, open.** Othello's `remainingPlyBound()` assumes at most two passes, even though passes can recur after placements. Use `2 * (64 - Long.bitCount(discs[0] | discs[1]))` to preserve a valid upper bound.
- **LOW, open.** `GameContract.transpositionsHashEqually()` can pass without comparing any transpositions. Assert a positive comparison count where that property is applicable, using fixed known examples for games whose random sample provides few transpositions.

No CRITICAL or HIGH findings remain open in the reviewed code. No build, tests, or artifact execution were performed for this review. The Surefire reports are historical artifacts and do not verify the current worktree.
