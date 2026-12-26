<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-README.md-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-Atual-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-README__ES.md-C60B1E?style=for-the-badge)](README_ES.md)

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
            Um Motor de Jogos Generalizados — Java 21 + Maven
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![IA](https://img.shields.io/badge/Paradigma-GPG%20%2F%20Busca-7B2CBF?style=for-the-badge)]()
[![JUnit](https://img.shields.io/badge/Testes-JUnit%205-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![Licença](https://img.shields.io/badge/Licença-Educacional-8B5CF6?style=for-the-badge)]()
[![Status](https://img.shields.io/badge/Status-Estável-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **Um motor de jogos generalizados**: xadrez, damas inglesas, Othello, Go e
> jogo-da-velha por trás de uma interface abstrata, dirigido por alpha-beta, MCTS,
> livros de abertura e tabelas de finais obtidas por análise retrógrada.

<br/>

![Jogos](https://img.shields.io/badge/Jogos-5-10B981?style=flat-square)
![Arquivos Java](https://img.shields.io/badge/Arquivos%20Java-34-ED8B00?style=flat-square)
![Testes](https://img.shields.io/badge/Arquivos%20de%20Teste-14-25A162?style=flat-square)
![Busca](https://img.shields.io/badge/Busca-4-7B2CBF?style=flat-square)

</div>

---

## 📑 Índice

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ Sistema**
- [Visão Geral](#-visão-geral)
- [Arquitetura do Sistema](#️-arquitetura-do-sistema)
- [Stack Tecnológica](#️-stack-tecnológica)
- [Padrões de Projeto](#-padrões-de-projeto-aplicados)
- [Estrutura do Projeto](#-estrutura-do-projeto)

**📦 Módulos**
- [Jogos](#-jogos)
- [Motores de Busca](#-motores-de-busca)
- [Livros de Abertura & Tabelas](#-livros-de-abertura--tabelas)
- [CLI & Arena de Partidas](#-cli--arena-de-partidas)

</td>
<td valign="top" width="50%">

**💼 Negócio**
- [Regras de Negócio](#-regras-de-negócio)
- [Requisitos Funcionais](#-requisitos-funcionais)
- [Requisitos Não Funcionais](#-requisitos-não-funcionais)

**📐 Design**
- [Modelo de Dados](#️-modelo-de-dados)
- [Fluxos do Sistema](#-fluxos-do-sistema)

**🔐 Segurança & Operação**
- [Segurança](#-segurança)
- [Instalação & Execução](#-instalação--execução)
- [Testes Automatizados](#-testes-automatizados)
- [Métricas & Monitoramento](#-métricas--monitoramento)
- [Limitações Conhecidas](#️-limitações-conhecidas)

</td>
</tr>
</table>

---

</details>

## 🌟 Visão Geral

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

**zugzwang** é um motor de jogos generalizados: uma interface abstrata `Game`; **xadrez, damas inglesas, Othello, Go e jogo-da-velha** a implementando; e todo algoritmo escrito uma única vez contra essa interface e nada mais — alpha-beta com todo o andaime moderno, busca por árvore de Monte Carlo com **RAVE** e propagação de prova, **livros de abertura**, e **tabelas de finais construídas por análise retrógrada**.

Adicionar um jogo o torna jogável por todos os algoritmos aqui — não *"adaptado para"*, mas jogável, sem código novo em lugar nenhum.

> 🧩 **Princípio central:** uma única interface `Game` (35+ arquivos, 5 jogos, 4 famílias de busca, 14 arquivos de teste).

### 🎯 Objetivos do Sistema

| Objetivo | Descrição |
|----------|-----------|
| 🎲 **Jogabilidade geral** | Uma interface, muitos jogos |
| 🔍 **Busca** | Alpha-beta + MCTS sobre a interface |
| 📖 **Livros de abertura** | Construtor e motor de livro reutilizáveis |
| 🏆 **Tabelas de finais** | Resolução de finais por análise retrógrada |
| ⚔️ **Arena** | Partidas motor contra motor |

---

</details>

## 🏗️ Arquitetura do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Arquitetura em Camadas

```mermaid
flowchart TB
    subgraph CLI["🖥️  CAMADA CLI"]
        C1["Main.java"]
        C2["Games.java"]
    end
    subgraph CORE["🧬  INTERFACE CENTRAL"]
        G["Game / Outcome / Player / Zobrist"]
    end
    subgraph ENGINES["🔍  MOTORES DE BUSCA"]
        MCTS["MonteCarloTreeSearch (RAVE + prova)"]
        AB["AlphaBeta / Minimax / TranspositionTable"]
        TAC["Tactical"]
        RND["RandomEngine"]
    end
    subgraph KB["📚  CONHECIMENTO"]
        BOOK["OpeningBook / BookEngine"]
        TB["Tablebase / RetrogradeSolver"]
    end
    subgraph GAMES["🎲  JOGOS"]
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

### Ideia Central

```mermaid
flowchart LR
    A[Interface Game] --> B{muitos algoritmos}
    B --> C[chess] --> A
    B --> D[othello] --> A
    B --> E[go] --> A
    B --> F[checkers] --> A
    B --> G[tictactoe] --> A
    C --> H[todos jogáveis em todo lugar, zero código novo]
```

---

</details>

## 🛠️ Stack Tecnológica

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| Camada | Tecnologia | Versão | Finalidade |
|--------|-----------|--------|------------|
| **🧠 Linguagem** | Java | 21 | Implementação central |
| **🔨 Build** | Maven | 3.x | Build & gerenciamento de dependências |
| **🧪 Testes** | JUnit 5 (Jupiter) | 5.x | Testes unitários e de integração |
| **🔍 Busca** | Alpha-beta, Minimax, MCTS | — | Seleção de lances |
| **📚 Conhecimento** | Livros de abertura, tabelas | — | Conhecimento de posições |

---

</details>

## 🎨 Padrões de Projeto Aplicados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| Padrão | Onde | Justificativa |
|--------|------|----------------|
| 🧬 **Strategy / Template Method** | interface `Game` | Uma abstração sobre muitos motores de regras |
| 🔍 **Algoritmo-sobre-interface** | `search/` | Cada motor escrito somente contra `Game` |
| 🧩 **Adapter / Plugin** | `games/book` | Plug novos jogos em todos os algoritmos |
| 🗂️ **Tabela de transposição** | `search/minimax/` | Reutiliza posições repetidas |
| 🔁 **Solução retrógrada** | `tablebase/RetrogradeSolver` | Constrói tabelas para trás |

---

</details>

## 📁 Estrutura do Projeto

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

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
├── 📄 README.md                       # 🇺🇸 Inglês (principal)
├── 📄 README_PT.md                    # 🇧🇷 Português
└── 📄 README_ES.md                    # 🇪🇸 Espanhol
```

---

</details>

## 📦 Módulos do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### 🎲 Jogos

Cinco jogos implementam a interface abstrata `Game`: **xadrez** (com função de avaliação), **damas inglesas**, **Othello**, **Go** e **jogo-da-velha** — cada um adicionando suas próprias regras de lance enquanto compartilha todos os algoritmos.

### 🔍 Motores de Busca

`search/mcts` oferece **busca por árvore de Monte Carlo com RAVE e propagação de prova**; `search/minimax` oferece **alpha-beta com todo o andaime moderno**, minimax puro e uma tabela de transposição; além de `Tactical` e `RandomEngine`.

### 📚 Livros de Abertura & Tabelas

`book/` constrói e consulta livros de abertura; `tablebase/` resolve finais por **análise retrógrada** (por exemplo, o caso KRK abaixo resolvendo 399.112 posições) com um `RetrogradeSolver` sobre domínios de finais plugáveis.

### 🖥️ CLI & Arena de Partidas

`cli/Main` e `cli/Games` dirigem o motor pelo console; `match/Arena` roda partidas motor contra motor e reporta `MatchResult`s.

---

</details>

## 💼 Regras de Negócio

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| # | Regra | Aplicação |
|---|-------|-----------|
| RN-01 | Um motor se comporta somente via interface `Game` | Sem ramificação específica de jogo na busca |
| RN-02 | Adicionar um jogo o torna jogável por todos os motores | Modelo de plugin dirigido por interface |
| RN-03 | A busca alpha-beta usa andaime moderno | Tabela de transposição + ordenação de lances |
| RN-04 | Tabelas são construídas por análise retrógrada | `RetrogradeSolver` percorre posições para trás |
| RN-05 | Posições reutilizam a tabela de transposição | `TranspositionTable` chaveada por hash Zobrist |

---

</details>

## ✅ Requisitos Funcionais

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| ID | Requisito | Prioridade | Status |
|----|-----------|------------|--------|
| **RF-01** | Implementar 5 jogos por trás de uma interface | 🔴 Alta | ✅ Implementado |
| **RF-02** | Busca alpha-beta com andaime completo | 🔴 Alta | ✅ Implementado |
| **RF-03** | MCTS com RAVE e propagação de prova | 🟡 Média | ✅ Implementado |
| **RF-04** | Construção/consulta de livro de abertura | 🟡 Média | ✅ Implementado |
| **RF-05** | Tabelas de finais via solução retrógrada | 🟡 Média | ✅ Implementado |
| **RF-06** | Arena motor contra motor | 🟢 Baixa | ✅ Implementado |
| **RF-07** | Comandos CLI (`solve`, `bench`) | 🟡 Média | ✅ Implementado |

---

</details>

## ⚡ Requisitos Não Funcionais

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| ID | Categoria | Requisito | Meta |
|----|-----------|-----------|------|
| **RNF-01** | 🧩 Composabilidade | Algoritmos desacoplados dos jogos | Contratos somente por interface |
| **RNF-02** | ⚡ Desempenho | Busca e solução de tabelas eficientes | Tabelas de transposição, 100k+ posições |
| **RNF-03** | 🧠 Escalabilidade | Novos jogos plugam com zero código novo | Arquitetura de plugin |
| **RNF-04** | 🧪 Correção | Finais resolvidos verificados | 399.112 posições KRK corretas |
| **RNF-05** | 🧩 Manutenibilidade | Pacotes modulares | book, cli, core, games, search, tablebase |

---

</details>

## 🗄️ Modelo de Dados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

> [!NOTE]
> O estado das posições é representado via hash Zobrist (`core/Zobrist`) e tabuleiros por jogo; nenhum store persistente.

| Entidade | Atributos |
|----------|-----------|
| 🎲 Game | interface abstrata de regras (estados, lances, resultado) |
| ♟️ Tabuleiro | representação por jogo + hash Zobrist |
| 📖 OpeningBook | mapa de posição → lance/linha do livro |
| 🏆 Tablebase | domínio de final → classificação resolvida (vitória/derrota/empate) |
| 🤖 MatchResult | motores, resultado, lances/plies |

---

</details>

## 🔄 Fluxos do Sistema

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Seleção de Lance do Motor

```mermaid
flowchart TD
    A([Posição]) --> B{Motor de livro?}
    B -- Sim --> C[Consultar livro de abertura]
    B -- Não/Nenhum --> D[Rodar busca]
    D --> E{Tabela disponível?}
    E -- Sim --> F[Consultar resultado resolvido]
    E -- Não --> G[Árvore de busca (alpha-beta / MCTS)]
    F --> H[Escolher melhor lance]
    G --> H
    style E fill:#1565C0,color:#fff
    style D fill:#2E7D32,color:#fff
```

### Construção Retrógrada de Tabela

```mermaid
flowchart LR
    A([Domínio de final]) --> B[Hash de todas as posições]
    B --> C[Marcar terminais vitória/derrota]
    C --> D[Iterar para trás]
    D --> E[Todas as posições classificadas]
    E --> F[Armazenar vitória/empate/derrota]
    style E fill:#1565C0,color:#fff
```

---

</details>

## 🔐 Segurança

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Notas

- Roda como motor/CLI local e não abre um listener de rede.
- Aceita comandos de console e arquivos locais `.book` e `.tb`; esses formatos têm limites de tamanho e validação estrutural.
- Não exige credenciais nem contém segredos da aplicação.

> [!WARNING]
> Motor educacional. Arquivos de livro e tabela-base não são assinados; a validação estrutural não prova que seus resultados sejam confiáveis. Sistemas que incorporem esta biblioteca devem aplicar controles próprios de acesso a caminhos e limites de recursos.

---

</details>

## 🚀 Instalação & Execução

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Pré-requisitos

```bash
java --version    # Java 21+
mvn --version
```

### Build

```bash
mvn clean package
```

### Executar

```bash
java -jar target/zugzwang.jar bench        # benchmarkar os motores

# Resolver uma tabela de final, ex. Rei + Torre vs Rei:
java -jar target/zugzwang.jar solve krk
```

> O solve KRK reporta 399.112 posições legais (175.168 vitórias, 201.700 derrotas, 22.244 empates, vitória mais longa em 31 plies).

---

</details>

## 🧪 Testes Automatizados

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

### Arquivos de Teste (14)

| Área | Cobre |
|------|-------|
| Núcleo | Abstrações Game/Player/Outcome |
| Jogos | Geração de lances de cada um dos 5 jogos |
| Busca | Correção de alpha-beta, minimax, MCTS |
| Tabela | Precisão da solução retrógrada |
| Livro | Construção e consulta do livro |
| Arena | Resultados de partidas cabeça a cabeça |

```bash
mvn test
```

---

</details>

## 📊 Métricas & Monitoramento

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

| Métrica | Valor |
|---------|-------|
| Arquivos Java (main) | 34 |
| Arquivos de teste | 14 |
| Jogos | 5 |
| Famílias de busca | 4 |
| Exemplo de solve | KRK: 399.112 posições (vitória mais longa em 31 plies) |

---

</details>

## ⚠️ Limitações Conhecidas

<details>
<summary>▶️ <strong>Clique para expandir / recolher esta seção</strong></summary>

> [!IMPORTANT]
> Construído como estudo de engenharia de jogos generalizados; não é um motor comercial de xadrez/Go de alto desempenho.

| Categoria | Problema | Status |
|-----------|----------|--------|
| 🎲 **Escala do Go** | Go 19×19 completo é extremamente grande | ⚠️ Aberto — jogável mas pesado |
| 📖 **Cobertura do livro** | Livros de abertura são gerados, não curados | ⚠️ Aberto — refinar conteúdo |
| 🏆 **Escopo das tabelas** | Domínios de finais limitados implementados | ⚠️ Aberto — mais domínios |
| 🧪 **Escopo do bench** | `bench` cobre casos embutidos | ⚠️ Aberto — expandir cenários |

</details>

---

<div align="center">

---

### zugzwang · Motor GPG

*Uma interface. Cinco jogos. Todo algoritmo aplicado — zero código novo.*

[![Java](https://img.shields.io/badge/Feito%20com-Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Construído%20com-Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)

<br/>

```
"No zugzwang, qualquer lance te piora — então procure o que não piora."
```

</div>
