# Archeville Super-Archy Tournament Scoreboard

A Java console application that manages the scoring and state of the Archeville
Super-Archy Tournament — a team archery competition.

## Features

- Team and archer registration
- Round-based scoring with progressive point values
- Same-circle team bonuses
- Shot corrections with full audit trail
- Reserve archer substitutions (one per team)
- Invalid input detection and rejection
- Detailed scoring explanations (EXPLAIN command)
- Automatic winner detection

## Requirements

- **Java 21** or later

That's it. Maven is bundled via the Maven Wrapper (`mvnw`).

## Quick Start

```bash
# Build
./mvnw clean package

# Run with the sample input
java -jar target/archeville-scoreboard-1.0.0.jar samples/sample-input.txt

# Run tests
./mvnw test
```

You can also pipe input via stdin:

```bash
cat samples/sample-input.txt | java -jar target/archeville-scoreboard-1.0.0.jar
```

## Input Format

The input is a text file (UTF-8) with this structure:

```
TEAMS
TeamName: Archer1, Archer2; reserve ReserveName
...

ORDER Archer1, Archer2, ...
A,B,C,D,E,F                     ← round results
CORRECTION ArcherName: Circle    ← correct last round
SUBSTITUTE Injured -> Reserve    ← replace archer
EXPLAIN TeamName                 ← show scoring history
```

See [samples/sample-input.txt](samples/sample-input.txt) for a complete example.

## Scoring Rules

| Circle | Round 1 | Round 2 | Round 3 | Round 4 | Round N |
|--------|---------|---------|---------|---------|---------|
| A      | 5       | 6       | 7       | 8       | N + 4   |
| B      | 4       | 5       | 6       | 7       | N + 3   |
| C      | 3       | 4       | 5       | 6       | N + 2   |
| D      | 2       | 3       | 4       | 5       | N + 1   |
| E      | 1       | 2       | 3       | 4       | N       |
| F      | 0       | 0       | 0       | 0       | 0       |

- **Bonus:** +2 points when both archers hit the same scoring circle in a round.
  Two misses (F + F) do not earn a bonus.
- **Winning:** The tournament ends when a team reaches 60+ points. If multiple
  teams qualify in the same round, the highest score wins.

## Design

The application uses a simple layered design with no external dependencies
(beyond JUnit 5 for testing):

```
Input (Parser)  →  Engine  →  Output (Printer)
                     ↕
                Domain Model
                (Tournament, Team, Archer, Shot, Circle)
```

**Key design decision:** Scores are computed from facts, not stored as running
totals. Every shot is recorded as a fact `(round, archer, circle)`. Individual
scores, team scores, and bonuses are all derived from these facts. This means:

- Corrections only change one fact — everything recomputes correctly.
- EXPLAIN and the scoreboard use the same computation — they can never disagree.
- Bonuses stay consistent automatically.

See [DESIGN.md](DESIGN.md) for the full technical design document.

## Assumptions

Where the specification was ambiguous, I made these assumptions:

1. Individual scores do **not** include the team bonus.
2. Two misses (F + F) do **not** earn a same-circle bonus.
3. Corrections apply to the most recently completed round only.
4. After a substitution, a new ORDER line is required before the next round.
5. Each team may substitute at most once.
6. If qualifying teams share the highest score, the result is reported as a tie.
7. A qualifying score is finalized after all corrections following that round
   have been read; in file mode, this happens at end-of-input.

## Testing

**118 automated tests** covering:

- Scoring across all circles and rounds (parameterized)
- Same-circle bonus (including F+F edge case)
- Circle parsing and validation
- Shot corrections with audit trail
- Team substitutions and all rejection cases
- Round processing and rejection
- Winner detection (single winner, multiple teams over 60)
- EXPLAIN with corrections and bonuses
- Multi-correction audit history and roster identity validation
- **Golden test:** full sample input → exact sample output comparison

```bash
./mvnw test
```

## Project Structure

```
├── DESIGN.md                       Technical design document
├── README.md                       This file
├── pom.xml                         Maven build configuration
├── samples/
│   ├── sample-input.txt            Sample tournament input
│   └── sample-output.txt           Expected output
└── src/
    ├── main/java/com/archeville/scoreboard/
    │   ├── Main.java               Entry point
    │   ├── domain/                 Core entities (Circle, Shot, Archer, Team, Tournament)
    │   ├── engine/                 TournamentEngine (orchestration + rules)
    │   ├── input/                  InputParser + Command (sealed interface)
    │   ├── output/                 ScoreboardPrinter (formatting)
    │   └── scoring/                ScoreCalculator (points + bonus)
    └── test/java/com/archeville/scoreboard/
        ├── GoldenTest.java         Full sample input/output comparison
        ├── domain/                 Domain model tests
        ├── engine/                 Engine tests (rules, edge cases)
        ├── input/                  Parser tests
        └── scoring/                Scoring tests (parameterized)
```

## What I Would Improve With More Time

- Configurable rules (board size, bonus amount, win threshold).
- Support for concurrent tournaments.
- Persistent audit log to file.
- Interactive REPL mode (line-by-line input with prompts).
