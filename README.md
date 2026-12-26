<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-Current-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-README__PT.md-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-README__ES.md-C60B1E?style=for-the-badge)](README_ES.md)

</div>

---

<div align="center">

```
███████╗██╗   ██╗ ██████╗ ███████╗██╗    ██╗ █████╗ ███╗   ██╗ ██████╗
╚══███╔╝██║   ██║██╔════╝ ██╔════╝██║    ██║██╔══██╗████╗  ██║██╔════╝
  ███╔╝ ██║   ██║██║  ███╗█████╗  ██║ █╗ ██║███████║██╔██╗ ██║██║  ███╗
 ███╔╝  ██║   ██║██║   ██║██╔══╝  ██║███╗██║██╔══██║██║╚██╗██║██║   ██║
███████╗╚██████╔╝╚██████╔╝███████╗╚███╔███╔╝██║  ██║██║ ╚████║╚██████╔╝
╚══════╝ ╚═════╝  ╚═════╝ ╚══════╝  ╚══╝╚══╝ ╚═╝  ╚═╝╚═╝  ╚═══╝ ╚═════╝
            A General Game Playing Engine — Java 21 + Maven
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![AI](https://img.shields.io/badge/Paradigm-GPG%20%2F%20Search-7B2CBF?style=for-the-badge)]()
[![JUnit](https://img.shields.io/badge/Tests-JUnit%205-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![License](https://img.shields.io/badge/License-Educational-8B5CF6?style=for-the-badge)]()
[![Status](https://img.shields.io/badge/Status-Stable-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **A general game playing engine**: chess, English draughts (checkers), Othello, Go and
> tic-tac-toe behind one abstract interface, driven by alpha-beta, MCTS, opening books
> and retrograde endgame tablebases.

<br/>

![Games](https://img.shields.io/badge/Games-5-10B981?style=flat-square)
![Java Files](https://img.shields.io/badge/Java%20Files-34-ED8B00?style=flat-square)
![Tests](https://img.shields.io/badge/Test%20Files-14-25A162?style=flat-square)
![Algorithms](https://img.shields.io/badge/Search-4-7B2CBF?style=flat-square)

</div>

---

## 📑 Table of Contents

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ System**
- [Overview](#-overview)
- [System Architecture](#-system-architecture)
- [Technology Stack](#-technology-stack)
- [Design Patterns](#-design-patterns-applied)
- [Project Structure](#-project-structure)

**📦 Modules**
- [Games](#-games)
- [Search Engines](#-search-engines)
- [Opening Books & Tablebases](#-opening-books--tablebases)
- [CLI & Match Arena](#-cli--match-arena)

</td>
<td valign="top" width="50%">

**💼 Business**
- [Business Rules](#-business-rules)
- [Functional Requirements](#-functional-requirements)
- [Non-Functional Requirements](#-non-functional-requirements)

**📐 Design**
- [Data Model](#-data-model)
- [System Flows](#-system-flows)

**🔐 Security & Ops**
- [Security](#-security)
- [Installation & Execution](#-installation--execution)
- [Automated Tests](#-automated-tests)
- [Metrics & Monitoring](#-metrics--monitoring)
- [Known Limitations](#-known-limitations)

</td>
</tr>
</table>

---

</details>

## 🌟 Overview

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

**zugzwang** is a general game playing engine: one abstract `Game` interface; **chess, English draughts, Othello, Go and tic-tac-toe** implementing it; and every algorithm written once against that interface and nothing else — alpha-beta with the full modern scaffolding, Monte Carlo tree search with **RAVE** and proof propagation, **opening books**, and **endgame tablebases built by retrograde analysis**.

Adding a game makes it playable by every algorithm here — *not* "adapted to", but playable, with no new code anywhere.

> 🧩 **Core principle:** a single `Game` interface (35+ files, 5 games, 4 search families, 14 test files).

### 🎯 System Objectives

| Objective | Description |
|-----------|-------------|
| 🎲 **General gameplay** | One interface, many games |
| 🔍 **Search** | Alpha-beta + MCTS over the interface |
| 📖 **Opening books** | Reusable book builder + engine |
| 🏆 **Tablebases** | Endgame solving via retrograde analysis |
| ⚔️ **Arena** | Head-to-head engine matches |

---

</details>

## 🏗️ System Architecture

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Layered Architecture

```mermaid
flowchart TB
    subgraph CLI["🖥️  CLI LAYER"]
        C1["Main.java"]
        C2["Games.java"]
    end
    subgraph CORE["🧬  CORE INTERFACE"]
        G["Game / Outcome / Player / Zobrist"]
    end
    subgraph ENGINES["🔍  SEARCH ENGINES"]
        MCTS["MonteCarloTreeSearch (RAVE + proof)"]
        AB["AlphaBeta / Minimax / TranspositionTable"]
        TAC["Tactical"]
        RND["RandomEngine"]
    end
    subgraph KB["📚  KNOWLEDGE"]
        BOOK["OpeningBook / BookEngine"]
        TB["Tablebase / RetrogradeSolver"]
    end
    subgraph GAMES["🎲  GAMES"]
        G1["Chess"] G2["Checkers"] G3["Othello"] G4["Go"] G5["TicTacToe"]
    end
    CLI --> CORE
    CORE --> ENGINES
    CORE --> KB
    CORE --> GAMES
    style CLI fill:#1e3a5f,color:#fff,stroke:#4a90d9
    style CORE fill:#7B2CBF,color:#fff
    style ENGINES fill:#1a3a1a,color:#fff,stroke:#4caf50
    style KB fill:#3a2a1a,color:#fff,stroke:#ffb74d
    style GAMES fill:#3a1a1a,color:#fff,stroke:#e57373
```

### Key Idea

```mermaid
flowchart LR
    A[Game interface] --> B{many algorithms}
    B --> C[chess] --> A
    B --> D[othello] --> A
    B --> E[go] --> A
    B --> F[checkers] --> A
    B --> G[tictactoe] --> A
    C --> H[all playable everywhere, zero new code]
```

---

</details>

## 🛠️ Technology Stack

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| Layer | Technology | Version | Purpose |
|-------|-----------|---------|---------|
| **🧠 Language** | Java | 21 | Core implementation |
| **🔨 Build** | Maven | 3.x | Build & dependency management |
| **🧪 Testing** | JUnit 5 (Jupiter) | 5.x | Unit and integration tests |
| **🔍 Search** | Alpha-beta, Minimax, MCTS | — | Move selection |
| **📚 Knowledge** | Opening books, tablebases | — | Position knowledge |

---

</details>

## 🎨 Design Patterns Applied

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| Pattern | Where | Rationale |
|---------|-------|-----------|
| 🧬 **Strategy / Template Method** | `Game` interface | One abstraction over many rules engine |
| 🔍 **Algorithm-on-interface** | `search/` | Every engine written against `Game` only |
| 🧩 **Adapter / Plugin** | `games/book` | Plug new games into all algorithms |
| 🗂️ **Transposition table** | `search/minimax/` | Reuse repeated positions |
| 🔁 **Retrograde solving** | `tablebase/RetrogradeSolver` | Build tablebases backward |

---

</details>

## 📁 Project Structure

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

```
zugzwang/
│
├── 📄 pom.xml                       # Java 21, JUnit 5
│
└── 📂 src/main/java/com/zugzwang/
    ├── 📂 book/                     # BookBuilder, BookEngine, OpeningBook
    ├── 📂 cli/                      # Main, Games
    ├── 📂 core/                     # Game, Outcome, Player, Zobrist
    ├── 📂 games/
    │   ├── 📂 checkers/             # Checkers, CheckersMove
    │   ├── 📂 chess/                # Chess, ChessEvaluation, ChessMove
    │   ├── 📂 go/                   # Go
    │   ├── 📂 othello/              # Othello
    │   └── 📂 tictactoe/            # TicTacToe
    ├── 📂 match/                    # Arena, MatchResult
    ├── 📂 search/                   # Engine, RandomEngine, Tactical...
    │   ├── 📂 mcts/                 # MonteCarloTreeSearch
    │   └── 📂 minimax/              # AlphaBeta, Minimax, TranspositionTable
    └── 📂 tablebase/                # Tablebase, RetrogradeSolver, *Domain
│
├── 📄 README.md                       # 🇺🇸 English (primary)
├── 📄 README_PT.md                    # 🇧🇷 Português
└── 📄 README_ES.md                    # 🇪🇸 Español
```

---

</details>

## 📦 System Modules

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### 🎲 Games

Five games implement the abstract `Game` interface: **chess** (with an evaluation function), **English draughts/checkers**, **Othello**, **Go** and **tic-tac-toe** — each adding its own move rules while sharing every algorithm.

### 🔍 Search Engines

`search/mcts` provides **Monte Carlo tree search with RAVE and proof propagation**; `search/minimax` provides **alpha-beta with full modern scaffolding**, plain minimax and a transposition table; plus `Tactical` and `RandomEngine`.

### 📚 Opening Books & Tablebases

`book/` builds and queries opening books; `tablebase/` solves endgames by **retrograde analysis** (e.g. the KRK example below solving 399,112 positions) with a `RetrogradeSolver` over pluggable endgame domains.

### 🖥️ CLI & Match Arena

`cli/Main` and `cli/Games` drive the engine from the console; `match/Arena` runs head-to-head matches between engines and reports `MatchResult`s.

---

</details>

## 💼 Business Rules

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| # | Rule | Enforcement |
|---|------|-------------|
| BR-01 | An engine behaves only via the `Game` interface | No game-specific branching in search |
| BR-02 | Adding a game makes it playable by all engines | Interface-driven plugin model |
| BR-03 | Alpha-beta search uses modern scaffolding | Transposition table + move ordering |
| BR-04 | Tablebases are built by retrograde analysis | `RetrogradeSolver` walks positions backward |
| BR-05 | Shares reuse the transposition table | `TranspositionTable` keyed by Zobrist hash |

---

</details>

## ✅ Functional Requirements

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| ID | Requirement | Priority | Status |
|----|-------------|----------|--------|
| **RF-01** | Implement 5 games behind one interface | 🔴 High | ✅ Implemented |
| **RF-02** | Alpha-beta search with full scaffolding | 🔴 High | ✅ Implemented |
| **RF-03** | MCTS with RAVE and proof propagation | 🟡 Medium | ✅ Implemented |
| **RF-04** | Opening book build/query | 🟡 Medium | ✅ Implemented |
| **RF-05** | Endgame tablebases via retrograde solving | 🟡 Medium | ✅ Implemented |
| **RF-06** | Engine head-to-head arena | 🟢 Low | ✅ Implemented |
| **RF-07** | CLI commands (`solve`, `bench`) | 🟡 Medium | ✅ Implemented |

---

</details>

## ⚡ Non-Functional Requirements

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| ID | Category | Requirement | Target |
|----|----------|-------------|--------|
| **RNF-01** | 🧩 Composability | Algorithms decoupled from games | Interface-only contracts |
| **RNF-02** | ⚡ Performance | Efficient search & tablebase solve | Transposition tables, 100k+ positions |
| **RNF-03** | 🧠 Scalability | New games plug in with zero new code | Plugin architecture |
| **RNF-04** | 🧪 Correctness | Solved endgames verified | 399,112 KRK positions correct |
| **RNF-05** | 🧩 Maintainability | Modular packages | book, cli, core, games, search, tablebase |

---

</details>

## 🗄️ Data Model

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

> [!NOTE]
> Position state is represented via Zobrist hashing (`core/Zobrist`) and per-game boards. Opening books and solved tablebases can be read from or written to local files.

| Entity | Attributes |
|--------|-----------|
| 🎲 Game | abstract rules interface (states, moves, outcome) |
| ♟️ Board | per-game representation + Zobrist hash |
| 📖 OpeningBook | map of position → move/book line |
| 🏆 Tablebase | endgame domain → solved classification (win/loss/draw) |
| 🤖 MatchResult | engines, outcome, moves/plies |

---

</details>

## 🔄 System Flows

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Engine Move Selection

```mermaid
flowchart TD
    A([Position]) --> B{Book engine?}
    B -- Yes --> C[Query opening book]
    B -- No/None --> D[Run search]
    D --> E{Tablebase available?}
    E -- Yes --> F[Look up solved outcome]
    E -- No --> G[Search tree (alpha-beta / MCTS)]
    F --> H[Pick best move]
    G --> H
    style E fill:#1565C0,color:#fff
    style D fill:#2E7D32,color:#fff
```

### Retrograde Tablebase Build

```mermaid
flowchart LR
    A([Endgame domain]) --> B[Hash all positions]
    B --> C[Mark terminal won/lost]
    C --> D[Iterate backward]
    D --> E[All positions classified]
    E --> F[Store win/draw/loss]
    style E fill:#1565C0,color:#fff
```

---

</details>

## 🔐 Security

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Notes

- Runs as a local engine/CLI and does not open a network listener.
- Accepts console input and optional local `.book` and `.tb` files; those file formats are bounded and structurally validated before use.
- Does not require credentials or contain application secrets.

> [!WARNING]
> Educational engine. Book and tablebase files are not signed, so structural validation does not prove their results are trustworthy. Applications embedding this library should apply their own path access controls and resource budgets.

---

</details>

## 🚀 Installation & Execution

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Prerequisites

```bash
java --version    # Java 21+
mvn --version
```

### Build

```bash
mvn clean package
```

### Run

```bash
java -jar target/zugzwang.jar bench        # benchmark the engines

# Solve an endgame tablebase, e.g. King + Rook vs King:
java -jar target/zugzwang.jar solve krk
```

> The KRK solve reports 399,112 legal positions (175,168 won, 201,700 lost, 22,244 drawn, longest win 31 plies).

---

</details>

## 🧪 Automated Tests

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

### Test Files (14)

| Area | Covers |
|------|--------|
| Core | Game/Player/Outcome abstractions |
| Games | Move generation for each of the 5 games |
| Search | Alpha-beta, minimax, MCTS correctness |
| Tablebase | Retrograde solving accuracy |
| Book | Opening book build & query |
| Arena | Head-to-head match results |

```bash
mvn test
```

---

</details>

## 📊 Metrics & Monitoring

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

| Metric | Value |
|--------|-------|
| Java files (main) | 34 |
| Test files | 14 |
| Games | 5 |
| Search families | 4 |
| Example solve | KRK: 399,112 positions (longest win 31 plies) |

---

</details>

## ⚠️ Known Limitations

<details>
<summary>▶️ <strong>Click to expand / collapse this section</strong></summary>

> [!IMPORTANT]
> Built as an engineering study of general game playing; not a commercial-strength chess/Go engine.

| Category | Issue | Status |
|----------|-------|--------|
| 🎲 **Go scale** | Full 19×19 Go is extremely large | ⚠️ Open — playable but heavy |
| 📖 **Book coverage** | Opening books are generated, not curated | ⚠️ Open — refine content |
| 🏆 **Tablebase scope** | Limited endgame domains implemented | ⚠️ Open — more domains |
| 🧪 **Bench scope** | `bench` covers built-in cases | ⚠️ Open — expand scenarios |

</details>

---

<div align="center">

---

### zugzwang · GPG Engine

*One interface. Five games. Every algorithm applied — zero new code.*

[![Java](https://img.shields.io/badge/Powered%20by-Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Built%20with-Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)

<br/>

```
"In zugzwang, any move makes you worse — so search for the one that doesn't."
```

</div>
