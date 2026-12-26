<div align="center">

**🌐 Choose Language / Selecione o Idioma / Elija el Idioma**

[![🇺🇸 English](https://img.shields.io/badge/🇺🇸%20English-README.md-005CA5?style=for-the-badge)](README.md)&nbsp;&nbsp;&nbsp;[![🇧🇷 Português](https://img.shields.io/badge/🇧🇷%20Português-README__PT.md-009C3B?style=for-the-badge)](README_PT.md)&nbsp;&nbsp;&nbsp;[![🇪🇸 Español](https://img.shields.io/badge/🇪🇸%20Español-Actual-C60B1E?style=for-the-badge)](README_ES.md)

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
            Un Motor de Juegos Generalizados — Java 21 + Maven
```

---

[![Java](https://img.shields.io/badge/Java-21-ED8B00?style=for-the-badge&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Build-Maven-C71A36?style=for-the-badge&logo=apachemaven&logoColor=white)](https://maven.apache.org/)
[![IA](https://img.shields.io/badge/Paradigma-GPG%20%2F%20Búsqueda-7B2CBF?style=for-the-badge)]()
[![JUnit](https://img.shields.io/badge/Pruebas-JUnit%205-25A162?style=for-the-badge&logo=junit5&logoColor=white)](https://junit.org/junit5/)
[![Licencia](https://img.shields.io/badge/Licencia-Educativa-8B5CF6?style=for-the-badge)]()
[![Estado](https://img.shields.io/badge/Estado-Estable-10B981?style=for-the-badge&logo=checkmarx&logoColor=white)]()

<br/>

> **Un motor de juegos generalizados**: ajedrez, damas inglesas, Othello, Go y
> tres en raya detrás de una interfaz abstracta, impulsado por alpha-beta, MCTS,
> libros de apertura y tablas de finales obtenidas por análisis retrógrado.

<br/>

![Juegos](https://img.shields.io/badge/Juegos-5-10B981?style=flat-square)
![Archivos Java](https://img.shields.io/badge/Archivos%20Java-34-ED8B00?style=flat-square)
![Pruebas](https://img.shields.io/badge/Archivos%20de%20Prueba-14-25A162?style=flat-square)
![Búsqueda](https://img.shields.io/badge/Búsqueda-4-7B2CBF?style=flat-square)

</div>

---

## 📑 Tabla de Contenidos

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

<table>
<tr>
<td valign="top" width="50%">

**🏗️ Sistema**
- [Resumen](#-resumen)
- [Arquitectura del Sistema](#️-arquitectura-del-sistema)
- [Stack Tecnológico](#️-stack-tecnológico)
- [Patrones de Diseño](#-patrones-de-diseño-aplicados)
- [Estructura del Proyecto](#-estructura-del-proyecto)

**📦 Módulos**
- [Juegos](#-juegos)
- [Motores de Búsqueda](#-motores-de-búsqueda)
- [Libros de Apertura & Tablas](#-libros-de-apertura--tablas)
- [CLI & Arena de Partidas](#-cli--arena-de-partidas)

</td>
<td valign="top" width="50%">

**💼 Negocio**
- [Reglas de Negocio](#-reglas-de-negocio)
- [Requisitos Funcionales](#-requisitos-funcionales)
- [Requisitos No Funcionales](#-requisitos-no-funcionales)

**📐 Diseño**
- [Modelo de Datos](#️-modelo-de-datos)
- [Flujos del Sistema](#-flujos-del-sistema)

**🔐 Seguridad & Operación**
- [Seguridad](#-seguridad)
- [Instalación & Ejecución](#-instalación--ejecución)
- [Pruebas Automatizadas](#-pruebas-automatizadas)
- [Métricas & Monitoreo](#-métricas--monitoreo)
- [Limitaciones Conocidas](#️-limitaciones-conocidas)

</td>
</tr>
</table>

---

</details>

## 🌟 Visión General

<details>
<summary>Haga clic para expandir o contraer esta sección</summary>

Esta sección resume el propósito y los flujos del proyecto. Consulte también las descripciones de módulos existentes en este README.

</details>


---

<div align="center">

---

### zugzwang · Motor GPG

*Una interfaz. Cinco juegos. Todos los algoritmos aplicados — cero código nuevo.*

[![Java](https://img.shields.io/badge/Hecho%20con-Java%2021-ED8B00?style=flat-square&logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Maven](https://img.shields.io/badge/Construido%20con-Maven-C71A36?style=flat-square&logo=apachemaven&logoColor=white)](https://maven.apache.org/)

<br/>

```
"En zugzwang, cualquier jugada te empeora — así que busca la que no lo hace."
```

</div>
## 🏗️ Arquitectura del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Arquitectura en Capas

```mermaid
flowchart TB
    subgraph CLI["🖥️  CAPA CLI"]
        C1["Main.java"]
        C2["Games.java"]
    end
    subgraph CORE["🧬  INTERFAZ CENTRAL"]
        G["Game / Outcome / Player / Zobrist"]
    end
    subgraph ENGINES["🔍  MOTORES DE BÚSQUEDA"]
        MCTS["MonteCarloTreeSearch (RAVE + prueba)"]
        AB["AlphaBeta / Minimax / TranspositionTable"]
        TAC["Tactical"]
        RND["RandomEngine"]
    end
    subgraph KB["📚  CONOCIMIENTO"]
        BOOK["OpeningBook / BookEngine"]
        TB["Tablebase / RetrogradeSolver"]
    end
    subgraph GAMES["🎲  JUEGOS"]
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

### Idea Central

```mermaid
flowchart LR
    A[Interfaz Game] --> B{muchos algoritmos}
    B --> C[chess] --> A
    B --> D[othello] --> A
    B --> E[go] --> A
    B --> F[checkers] --> A
    B --> G[tictactoe] --> A
    C --> H[todos jugables en todo lugar, cero código nuevo]
```

---

</details>

## 🛠️ Stack Tecnológico

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| Capa | Tecnología | Versión | Propósito |
|------|-----------|---------|-----------|
| **🧠 Lenguaje** | Java | 21 | Implementación central |
| **🔨 Build** | Maven | 3.x | Build & gestión de dependencias |
| **🧪 Pruebas** | JUnit 5 (Jupiter) | 5.x | Pruebas unitarias y de integración |
| **🔍 Búsqueda** | Alpha-beta, Minimax, MCTS | — | Selección de jugadas |
| **📚 Conocimiento** | Libros de apertura, tablas | — | Conocimiento de posiciones |

---

</details>

## 🎨 Patrones de Diseño Aplicados

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| Patrón | Dónde | Justificación |
|--------|-------|---------------|
| 🧬 **Strategy / Template Method** | interfaz `Game` | Una abstracción sobre muchos motores de reglas |
| 🔍 **Algoritmo-sobre-interfaz** | `search/` | Cada motor escrito solo contra `Game` |
| 🧩 **Adapter / Plugin** | `games/book` | Conectar nuevos juegos a todos los algoritmos |
| 🗂️ **Tabla de transposición** | `search/minimax/` | Reutilizar posiciones repetidas |
| 🔁 **Solución retrógrada** | `tablebase/RetrogradeSolver` | Construir tablas hacia atrás |

---

</details>

## 📁 Estructura del Proyecto

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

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
├── 📄 README.md                       # 🇺🇸 Inglés (principal)
├── 📄 README_PT.md                    # 🇧🇷 Portugués
└── 📄 README_ES.md                    # 🇪🇸 Español
```

---

</details>

## 📦 Módulos del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### 🎲 Juegos

Cinco juegos implementan la interfaz abstracta `Game`: **ajedrez** (con función de evaluación), **damas inglesas**, **Othello**, **Go** y **tres en raya** — cada uno añadiendo sus propias reglas de jugada mientras comparten todos los algoritmos.

### 🔍 Motores de Búsqueda

`search/mcts` ofrece **búsqueda por árbol de Monte Carlo con RAVE y propagación de prueba**; `search/minimax` ofrece **alpha-beta con todo el andamiaje moderno**, minimax puro y una tabla de transposición; además de `Tactical` y `RandomEngine`.

### 📚 Libros de Apertura & Tablas

`book/` construye y consulta libros de apertura; `tablebase/` resuelve finales por **análisis retrógrado** (por ejemplo, el caso KRK abajo resolviendo 399.112 posiciones) con un `RetrogradeSolver` sobre dominios de finales conectables.

### 🖥️ CLI & Arena de Partidas

`cli/Main` y `cli/Games` dirigen el motor desde la consola; `match/Arena` ejecuta partidas motor contra motor y reporta `MatchResult`s.

---

</details>

## 💼 Reglas de Negocio

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| # | Regla | Aplicación |
|---|-------|------------|
| RN-01 | Un motor se comporta solo vía interfaz `Game` | Sin ramificación específica de juego en la búsqueda |
| RN-02 | Agregar un juego lo hace jugable por todos los motores | Modelo de plugin dirigido por interfaz |
| RN-03 | La búsqueda alpha-beta usa andamiaje moderno | Tabla de transposición + ordenación de jugadas |
| RN-04 | Las tablas se construyen por análisis retrógrado | `RetrogradeSolver` recorre posiciones hacia atrás |
| RN-05 | Las posiciones reutilizan la tabla de transposición | `TranspositionTable` claveada por hash Zobrist |

---

</details>

## ✅ Requisitos Funcionales

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| ID | Requisito | Prioridad | Estado |
|----|-----------|-----------|--------|
| **RF-01** | Implementar 5 juegos detrás de una interfaz | 🔴 Alta | ✅ Implementado |
| **RF-02** | Búsqueda alpha-beta con andamiaje completo | 🔴 Alta | ✅ Implementado |
| **RF-03** | MCTS con RAVE y propagación de prueba | 🟡 Media | ✅ Implementado |
| **RF-04** | Construcción/consulta de libro de apertura | 🟡 Media | ✅ Implementado |
| **RF-05** | Tablas de finales vía solución retrógrada | 🟡 Media | ✅ Implementado |
| **RF-06** | Arena motor contra motor | 🟢 Baja | ✅ Implementado |
| **RF-07** | Comandos CLI (`solve`, `bench`) | 🟡 Media | ✅ Implementado |

---

</details>

## ⚡ Requisitos No Funcionales

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| ID | Categoría | Requisito | Meta |
|----|-----------|-----------|------|
| **RNF-01** | 🧩 Componibilidad | Algoritmos desacoplados de los juegos | Contratos solo por interfaz |
| **RNF-02** | ⚡ Rendimiento | Búsqueda y solución de tablas eficientes | Tablas de transposición, 100k+ posiciones |
| **RNF-03** | 🧠 Escalabilidad | Nuevos juegos conectan con cero código nuevo | Arquitectura de plugin |
| **RNF-04** | 🧪 Corrección | Finales resueltos verificados | 399.112 posiciones KRK correctas |
| **RNF-05** | 🧩 Mantenibilidad | Paquetes modulares | book, cli, core, games, search, tablebase |

---

</details>

## 🗄️ Modelo de Datos

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

> [!NOTE]
> El estado de las posiciones se representa mediante hash Zobrist (`core/Zobrist`) y tableros por juego. Los libros de aperturas y las tablas de finales se pueden leer o guardar en archivos locales.

| Entidad | Atributos |
|---------|-----------|
| 🎲 Game | interfaz abstracta de reglas (estados, jugadas, resultado) |
| ♟️ Tablero | representación por juego + hash Zobrist |
| 📖 OpeningBook | mapa de posición → jugada/línea del libro |
| 🏆 Tablebase | dominio de final → clasificación resuelta (victoria/derrota/empate) |
| 🤖 MatchResult | motores, resultado, jugadas/plies |

---

</details>

## 🔄 Flujos del Sistema

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Selección de Jugada del Motor

```mermaid
flowchart TD
    A([Posición]) --> B{¿Motor de libro?}
    B -- Sí --> C[Consultar libro de apertura]
    B -- No/Ninguno --> D[Ejecutar búsqueda]
    D --> E{¿Tabla disponible?}
    E -- Sí --> F[Consultar resultado resuelto]
    E -- No --> G[Árbol de búsqueda (alpha-beta / MCTS)]
    F --> H[Elegir mejor jugada]
    G --> H
    style E fill:#1565C0,color:#fff
    style D fill:#2E7D32,color:#fff
```

### Construcción Retrógrada de Tabla

```mermaid
flowchart LR
    A([Dominio de final]) --> B[Hash de todas las posiciones]
    B --> C[Marcar terminales victoria/derrota]
    C --> D[Iterar hacia atrás]
    D --> E[Todas las posiciones clasificadas]
    E --> F[Almacenar victoria/empate/derrota]
    style E fill:#1565C0,color:#fff
```

---

</details>

## 🔐 Seguridad

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Notas

- Se ejecuta como motor/CLI local y no abre un listener de red.
- Acepta comandos de consola y archivos locales `.book` y `.tb`; estos formatos tienen límites de tamaño y validación estructural.
- No requiere credenciales ni contiene secretos de aplicación.

> [!WARNING]
> Motor educativo. Los archivos de libros y tablas no están firmados; la validación estructural no demuestra que sus resultados sean confiables. Las aplicaciones que integren esta biblioteca deben aplicar sus propios controles de acceso a rutas y límites de recursos.

---

</details>

## 🚀 Instalación & Ejecución

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Prerrequisitos

```bash
java --version    # Java 21+
mvn --version
```

### Build

```bash
mvn clean package
```

### Ejecutar

```bash
java -jar target/zugzwang.jar bench        # hacer benchmark de los motores

# Resolver una tabla de final, ej. Rey + Torre vs Rey:
java -jar target/zugzwang.jar solve krk
```

> El solve KRK reporta 399.112 posiciones legales (175.168 victorias, 201.700 derrotas, 22.244 empates, victoria más larga en 31 plies).

---

</details>

## 🧪 Pruebas Automatizadas

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

### Archivos de Prueba (14)

| Área | Cubre |
|------|-------|
| Núcleo | Abstracciones Game/Player/Outcome |
| Juegos | Generación de jugadas de cada uno de los 5 juegos |
| Búsqueda | Corrección de alpha-beta, minimax, MCTS |
| Tabla | Precisión de la solución retrógrada |
| Libro | Construcción y consulta del libro |
| Arena | Resultados de partidas cara a cara |

```bash
mvn test
```

---

</details>

## 📊 Métricas & Monitorización

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

| Métrica | Valor |
|---------|-------|
| Archivos Java (main) | 34 |
| Archivos de prueba | 14 |
| Juegos | 5 |
| Familias de búsqueda | 4 |
| Ejemplo de solve | KRK: 399.112 posiciones (victoria más larga en 31 plies) |

---

</details>

## ⚠️ Limitaciones Conocidas

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

> [!IMPORTANT]
> Construido como estudio de ingeniería de juegos generalizados; no es un motor comercial de ajedrez/Go de alto rendimiento.

| Categoría | Problema | Estado |
|-----------|----------|--------|
| 🎲 **Escala del Go** | El Go 19×19 completo es extremadamente grande | ⚠️ Abierto — jugable pero pesado |
| 📖 **Cobertura del libro** | Los libros de apertura se generan, no se curan | ⚠️ Abierto — refinar contenido |
| 🏆 **Alcance de las tablas** | Dominios de finales limitados implementados | ⚠️ Abierto — más dominios |
| 🧪 **Alcance del bench** | `bench` cubre casos incorporados | ⚠️ Abierto — ampliar escenarios |

</details>

### 🌟 Resumen

<details>
<summary>▶️ <strong>Haga clic para expandir / contraer esta sección</strong></summary>

**zugzwang** es un motor de juegos generalizados: una interfaz abstracta `Game`; **ajedrez, damas inglesas, Othello, Go y tres en raya** implementándola; y cada algoritmo escrito una sola vez contra esa interfaz y nada más — alpha-beta con todo el andamiaje moderno, búsqueda por árbol de Monte Carlo con **RAVE** y propagación de prueba, **libros de apertura**, y **tablas de finales construidas por análisis retrógrado**.

Agregar un juego lo hace jugable por todos los algoritmos aquí — no *"adaptado para"*, sino jugable, sin código nuevo en ninguna parte.

> 🧩 **Principio central:** una única interfaz `Game` (35+ archivos, 5 juegos, 4 familias de búsqueda, 14 archivos de prueba).

### 🎯 Objetivos del Sistema

| Objetivo | Descripción |
|----------|-------------|
| 🎲 **Jugabilidad general** | Una interfaz, muchos juegos |
| 🔍 **Búsqueda** | Alpha-beta + MCTS sobre la interfaz |
| 📖 **Libros de apertura** | Constructor y motor de libro reutilizables |
| 🏆 **Tablas de finales** | Resolución de finales por análisis retrógrado |
| ⚔️ **Arena** | Partidas motor contra motor |

---

</details>
