# Archeville Scoreboard

A deterministic, event-fact state engine and audit-trail scoreboard in **Java 21** (zero external runtime dependencies, **118 automated JUnit 5 tests**).

Built around a **store-the-facts, derive-the-totals** model: every arrow shot is recorded as a structured fact (`(round, archer, circle, circleHistory)`) rather than mutating running sums. Individual standings, team totals, same-circle bonuses, and multi-correction explanations (`EXPLAIN`) are always computed from the same source of truth so totals and audit history can never drift out of sync.

## Architecture & Highlights

- **Fact-First State & Audit Trail (`Shot`, `Tournament`):** Every correction appends to an unmodifiable chronological `circleHistory` instead of overwriting history, preserving full multi-correction traceability for `EXPLAIN`.
- **Recomputed Derived State (`ScoreCalculator`):** Totals and team bonuses are derived deterministically on demand, eliminating stale-counter bugs after inline corrections or reserve substitutions.
- **Exhaustive Java 21 Dispatch (`Command` sealed interface):** Command variants (`Order`, `Round`, `Correction`, `Substitution`, `Explain`, `Blank`) use Java 21 records and sealed-type pattern matching.
- **Zero-Exception Validation Boundaries:** Invalid commands return typed rejection results instead of throwing exceptions or partially mutating tournament state; failed rounds stay at the same round number until valid input arrives.
- **Zero Runtime Dependencies:** Uses pure Java 21 standard library code with Maven Wrapper (`mvnw`) and JUnit 5 for tests.

```
Input (Parser)  →  Engine  →  Output (Printer)
                     ↕
                Domain Model
   (Tournament, Team, Archer, Shot, Circle)
```

For architectural details, invariants, and command processing flow, see [DESIGN.md](DESIGN.md).

## Features

- Team & active/reserve archer roster registration with uniqueness checks
- Round-based progressive scoring across concentric circles (`A` through `F`)
- Same-circle team bonuses (`+2` when both active archers hit the same non-miss circle)
- Post-round shot corrections with complete chronological audit trail (`CORRECTION`)
- One-time injury substitutions (`SUBSTITUTE`) preserving historical round scores while requiring fresh archer mapping (`ORDER`)
- Detailed itemized point & bonus breakdowns (`EXPLAIN`)
- Invalid input rejection without state corruption
- Tie-aware provisional & final winner detection at `60+` points

## Quick Start

Requires **Java 21+**. Maven is bundled via the Maven Wrapper (`./mvnw` / `mvnw.cmd`).

```bash
# Run all 118 unit and golden integration tests
./mvnw test

# Build executable shaded JAR
./mvnw clean package

# Execute with sample tournament file
java -jar target/archeville-scoreboard-1.0.0.jar samples/sample-input.txt

# Or stream commands via stdin
cat samples/sample-input.txt | java -jar target/archeville-scoreboard-1.0.0.jar
```

## Input Format

```text
TEAMS
TeamName: Archer1, Archer2; reserve ReserveName
...

ORDER Archer1, Archer2, ...
A,B,C,D,E,F                     # round results mapped to active ORDER
CORRECTION ArcherName: Circle    # correct shot in the latest round
SUBSTITUTE Injured -> Reserve    # swap injured archer for reserve
EXPLAIN TeamName                 # itemized scoring + correction audit history
```

See [samples/sample-input.txt](samples/sample-input.txt) and [samples/sample-output.txt](samples/sample-output.txt) for a complete trace.

## Scoring Rules & Invariants

| Circle | Round 1 | Round 2 | Round 3 | Round 4 | Round `N` |
|--------|---------|---------|---------|---------|-----------|
| `A`    | 5       | 6       | 7       | 8       | `N + 4`   |
| `B`    | 4       | 5       | 6       | 7       | `N + 3`   |
| `C`    | 3       | 4       | 5       | 6       | `N + 2`   |
| `D`    | 2       | 3       | 4       | 5       | `N + 1`   |
| `E`    | 1       | 2       | 3       | 4       | `N`       |
| `F`    | 0       | 0       | 0       | 0       | `0`       |

1. Individual totals exclude team same-circle bonuses (`+2` awarded only to the team).
2. Double misses (`F + F`) do not award a same-circle bonus.
3. `CORRECTION` targets the most recently completed round only, retaining multi-correction history cleanly.
4. After `SUBSTITUTE`, a new `ORDER` line must precede the next round.
5. Each team is limited to at most one substitution per tournament.
6. Qualifying `60+` scores remain provisional until trailing corrections finish; equal top scores report a tie.

## Testing

**118 automated JUnit 5 tests** verify domain invariants, parameterized scoring, validation rejections, substitutions, corrections, `EXPLAIN` output, and end-to-end sample execution (`GoldenTest`):

```bash
./mvnw test
```

## Project Structure

```text
├── .github/workflows/ci.yml        CI workflow running JUnit 5 suite on Java 21
├── DESIGN.md                       Technical design and invariants
├── LICENSE                         MIT License
├── README.md                       Project overview and usage
├── pom.xml                         Maven build configuration (Java 21)
├── samples/
│   ├── sample-input.txt            Sample tournament input stream
│   └── sample-output.txt           Expected console output
└── src/
    ├── main/java/com/archeville/scoreboard/
    │   ├── Main.java               CLI / stdin entry point
    │   ├── domain/                 Core entities (Circle, Shot, Archer, Team, Tournament)
    │   ├── engine/                 TournamentEngine (command dispatch & rule enforcement)
    │   ├── input/                  InputParser + Command (Java 21 sealed interface)
    │   ├── output/                 ScoreboardPrinter (tables & EXPLAIN audit view)
    │   └── scoring/                ScoreCalculator (derived point & bonus formulas)
    └── test/java/com/archeville/scoreboard/
        ├── GoldenTest.java         End-to-end sample input/output regression tests
        ├── domain/                 Domain model, roster & shot-history tests
        ├── engine/                 Engine state transition & edge-case tests
        ├── input/                  Parser & validation tests
        └── scoring/                Parameterized scoring & bonus tests
```

## Roadmap

- Configurable scoring tables, bonus thresholds, and target win scores via external config.
- Append-only JSONL audit log persistence for replay and offline inspection.
- Multi-tournament / concurrent session execution support.
- Interactive terminal REPL mode alongside batch file streaming.

## License

Licensed under the [MIT License](LICENSE).
