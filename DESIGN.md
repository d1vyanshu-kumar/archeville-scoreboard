# Archeville Super-Archy Tournament Scoreboard — Technical Design

## 1. Goal

A Java console application that reads tournament input line by line, maintains a
scoreboard with correct individual scores, team scores, and bonuses, handles
corrections and substitutions, rejects invalid input, explains every point
earned, and declares a winner.

## 2. Non-Goals

- No web server, REST API, or UI.
- No database — all state lives in memory.
- No framework (Spring, Quarkus, etc.).
- No external libraries beyond JUnit 5 for testing.

## 3. Domain Invariants & Design Decisions

Key behavioral contracts and edge-case invariants enforced by the engine:

| ID | Rule / Invariant | Category |
|---|---|---|
| R1 | Individual scores do NOT include the team bonus. The bonus is a team-level award. | Design Decision |
| R2 | Two `F` hits (both miss) do NOT earn a same-circle bonus. `F` means miss, not a scoring circle. | Design Decision |
| R3 | A correction applies only to the most recently completed round and only to an archer who shot in that round. | Design Decision |
| R4 | A correction to the currently recorded circle is accepted and retained in the audit trail, even though it does not change the score. | Design Decision |
| R5 | The same arrow can be corrected multiple times before the next round starts; the complete correction sequence is preserved for `EXPLAIN`. | Design Decision |
| R6 | If a round line is rejected, the next valid round line retries the same round (the round number does not advance). | Design Decision |
| R7 | After a substitution, a new `ORDER` line is required before the next round line. Round lines without a valid `ORDER` after substitution are rejected. | Design Decision |
| R8 | Each team may substitute at most once during an entire tournament. | Core Rule |
| R9 | A score of 60+ stays provisional until final-round corrections finish; winner finalization occurs on end-of-input or before a subsequent round begins. | Core Rule |
| R10 | If two or more teams reach 60+ in the same round with an equal highest score, all tied teams are reported cleanly. | Design Decision |
| R11 | If input ends before any team reaches 60, the engine prints final standings alongside `No winner yet.` | Design Decision |
| R12 | Each `ORDER` line lists active archers (two per team), mapping comma-separated round entries deterministically. | Core Rule |

## 4. Key Design Decision: Facts Over Totals

**Store the facts. Compute the scores.**

The application stores every shot as a fact: `(round, archer, circle, circleHistory)`.
All scores — individual totals, team totals, bonuses — are computed from these
facts on demand.

Why this matters:
- **Corrections** only change one fact. All derived numbers recompute correctly.
- **EXPLAIN** and the scoreboard use the same computation, so they can never
  disagree.
- **Bonuses** are always consistent with the actual shots. No "forgot to update
  the bonus counter" bugs.

For this tournament size (a few teams, a few rounds), computing from facts on
every query is negligible cost.

## 5. Domain Model

```
Circle          enum: A, B, C, D, E, F
Archer          record(name, teamName)
Team            name, archer1, archer2, reserve, activeArchers, substitutionUsed
Shot            round, archerName, circle, circleHistory (initial value + corrections)
Tournament      list of Teams, list of all Shots, currentRound, archerOrder,
                finished, winner
```

Key points:
- `Shot.circleHistory` retains the initial recorded circle and every accepted
  correction. This lets EXPLAIN show both a simple correction and a complete
  multi-correction audit trail.
- `Team.activeArchers` changes on substitution. Historical shots from the
  injured archer remain in the shot list and still count toward the team total.
- All archers (including injured and reserve-before-activation) are tracked.

## 6. Scoring Rules (Formalized)

For round `r` (1-indexed) and circle `c`:

```
points(r, A) = r + 4
points(r, B) = r + 3
points(r, C) = r + 2
points(r, D) = r + 1
points(r, E) = r
points(r, F) = 0
```

Equivalently: `points(r, c) = c == F ? 0 : (r + 4 - ordinal(c))` where
A=0, B=1, C=2, D=3, E=4.

**Team bonus:** If a team's two active archers both hit the same circle in a
round AND that circle is not F → +2 bonus for that round.

**Team score** = sum of all individual shot points for the team's archers
(including injured) + sum of all bonuses.

**Individual score** = sum of that archer's shot points (no bonus included).

## 7. Processing Flow

```
Read line
  ├── TEAMS block → register teams and archers
  ├── ORDER ... → set archer mapping for round lines
  ├── comma-separated values → process as round
  │     ├── validate (count, valid circles)
  │     ├── if invalid → reject, print reason, do NOT advance round
  │     └── if valid → record shots, compute scores, print scoreboard
  ├── CORRECTION archer: circle → find & update shot, recompute, print updated scoreboard
  ├── SUBSTITUTE old -> new → validate, update team, require new ORDER
  ├── EXPLAIN team → print detailed scoring history
  └── end of input → finalize a qualifying team after final-round corrections
```

## 8. Error Handling Philosophy

Rejections are **normal results**, not exceptions.

Each command processor returns either a `Success` or a `Rejection(line, reason)`.
The main loop prints rejection messages and continues.

Invalid input never partially modifies tournament state. Validation happens
before mutation.

## 9. Output Format

Standard console output specification:
- After each round: team scores, individual scores, bonus points (3 tables).
- After a correction: same 3 tables with header "Round N (corrected: ...)".
- After EXPLAIN: itemized point lines for the team.
- After substitution: confirmation message.
- Rejection: `Rejected line "...": reason. Waiting for round N again.`
- Winner: `Game over. <team> won.`; an equal highest qualifying score is reported as a tie.

## 10. Testing Strategy

| Level | What | Tool |
|-------|------|------|
| Unit | Circle scoring across rounds, bonus logic | JUnit 5 parameterized |
| Unit | Parser for each command type | JUnit 5 |
| Unit | Correction/substitution validation | JUnit 5 |
| Integration | Full sample input → compare to expected output | JUnit 5 |
| Edge cases | F+F no bonus, double correction, second sub rejected, etc. | JUnit 5 |

## 11. Roadmap

- Configurable rule sets (target board size, bonus amounts, winning threshold).
- Append-only persistent event-log export to disk / JSONL.
- Interactive REPL mode vs. batch file-streaming toggle.
- Localized output formatting support.
