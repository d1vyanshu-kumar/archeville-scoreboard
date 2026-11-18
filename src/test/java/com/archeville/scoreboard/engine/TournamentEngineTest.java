package com.archeville.scoreboard.engine;

import com.archeville.scoreboard.domain.*;
import com.archeville.scoreboard.output.ScoreboardPrinter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link TournamentEngine} — the main orchestrator.
 *
 * <p>These tests verify business rules: round processing, corrections,
 * substitutions, rejections, EXPLAIN, and winner detection.
 */
class TournamentEngineTest {

    private Tournament tournament;
    private TournamentEngine engine;
    private ByteArrayOutputStream outputBuffer;

    @BeforeEach
    void setUp() {
        Team gyrhuna = new Team("Gyrhuna",
                new Archer("Alice", "Gyrhuna"),
                new Archer("Bob", "Gyrhuna"),
                new Archer("Charlie", "Gyrhuna"));

        Team achni = new Team("Achni",
                new Archer("Dan", "Achni"),
                new Archer("Eve", "Achni"),
                new Archer("Frank", "Achni"));

        tournament = new Tournament(List.of(gyrhuna, achni));

        outputBuffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outputBuffer, true, StandardCharsets.UTF_8);
        ScoreboardPrinter printer = new ScoreboardPrinter(out);
        engine = new TournamentEngine(tournament, printer);
    }

    private String output() {
        return outputBuffer.toString(StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------
    // Round processing
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Round processing")
    class RoundProcessing {

        @Test
        @DisplayName("Processes a valid round and prints scoreboard")
        void validRound() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");

            String out = output();
            assertTrue(out.contains("Round 1"));
            assertTrue(out.contains("Gyrhuna: 9"));  // A(5)+B(4)=9
            assertTrue(out.contains("Achni: 5"));     // C(3)+D(2)=5
            assertTrue(out.contains("Alice: 5"));
            assertTrue(out.contains("Bob: 4"));
            assertEquals(2, tournament.currentRound());
        }

        @Test
        @DisplayName("Rejects round without ORDER")
        void rejectsWithoutOrder() {
            engine.processLine("A,B,C,D");

            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("No ORDER defined"));
            assertEquals(1, tournament.currentRound()); // not advanced
        }

        @Test
        @DisplayName("Rejects round with wrong number of values")
        void rejectsWrongCount() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C"); // 3 instead of 4

            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("Expected 4"));
            assertEquals(1, tournament.currentRound());
        }

        @Test
        @DisplayName("Rejects round with invalid circle")
        void rejectsInvalidCircle() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,G,D");

            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("G is not a circle"));
            assertEquals(1, tournament.currentRound());
        }

        @Test
        @DisplayName("Rejected round doesn't advance round number")
        void rejectedRoundSameNumber() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,G,D"); // rejected
            engine.processLine("A,B,C,D"); // retry: still round 1

            assertTrue(output().contains("Round 1"));
            assertEquals(2, tournament.currentRound());
        }

        @Test
        @DisplayName("Same-circle bonus calculated correctly")
        void sameCircleBonus() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,A,B,C"); // Alice and Bob both hit A

            assertTrue(output().contains("Gyrhuna: 12"));  // 5+5+2 bonus
            assertTrue(output().contains("Gyrhuna: 2"));   // bonus section
        }

        @Test
        @DisplayName("Rejects ORDER with duplicate archer names")
        void rejectsDuplicateOrder() {
            engine.processLine("ORDER Alice, Alice, Dan, Eve");
            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("Duplicate"));
        }

        @Test
        @DisplayName("Rejects ORDER with unknown archer")
        void rejectsUnknownInOrder() {
            engine.processLine("ORDER Alice, Bob, Dan, Unknown");
            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("not a known archer"));
        }

        @Test
        @DisplayName("Rejects ORDER with inactive reserve")
        void rejectsReserveInOrder() {
            engine.processLine("ORDER Alice, Charlie, Dan, Eve");
            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("not an active archer"));
        }

        @Test
        @DisplayName("Rejects ORDER with wrong number of archers")
        void rejectsWrongCountOrder() {
            engine.processLine("ORDER Alice, Bob, Dan");
            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("4 active archers"));
        }
    }

    // ---------------------------------------------------------------
    // Corrections
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Corrections")
    class Corrections {

        @Test
        @DisplayName("Applies correction and reprints scoreboard")
        void appliesCorrection() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("CORRECTION Bob: A");

            String out = output();
            assertTrue(out.contains("corrected: Bob B -> A"));
            assertTrue(out.contains("Gyrhuna: 12")); // 5+5+2 bonus
        }

        @Test
        @DisplayName("Correction creates a bonus that wasn't there")
        void correctionCreatesBonus() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D"); // no Gyrhuna bonus (A≠B)

            // Before correction: Gyrhuna bonus = 0
            assertEquals(0, tournament.teamBonus("Gyrhuna"));

            engine.processLine("CORRECTION Bob: A"); // now both hit A

            assertEquals(2, tournament.teamBonus("Gyrhuna"));
        }

        @Test
        @DisplayName("Rejects correction before any round")
        void rejectsCorrectionBeforeRound() {
            engine.processLine("CORRECTION Alice: A");
            assertTrue(output().contains("No completed round"));
        }

        @Test
        @DisplayName("Rejects correction for unknown archer")
        void rejectsUnknownArcher() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("CORRECTION Unknown: A");

            assertTrue(output().contains("did not shoot"));
        }

        @Test
        @DisplayName("Records a no-op correction in the audit trail")
        void recordsNoOpCorrection() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("CORRECTION Bob: B"); // Bob already has B

            assertEquals(4, tournament.individualScore("Bob"));
            assertTrue(output().contains("corrected: Bob B -> B"));
            assertEquals(List.of(Circle.B, Circle.B),
                    tournament.findShot("Bob", 1).circleHistory());
        }
    }

    // ---------------------------------------------------------------
    // Substitutions
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Substitutions")
    class Substitutions {

        @Test
        @DisplayName("Valid substitution prints confirmation")
        void validSubstitution() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Alice -> Charlie");

            assertTrue(output().contains("Charlie replaces Alice from round 2"));
        }

        @Test
        @DisplayName("Requires new ORDER after substitution")
        void requiresNewOrder() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Alice -> Charlie");
            engine.processLine("A,B,C,D"); // no ORDER → rejected

            assertTrue(output().contains("New ORDER required"));
        }

        @Test
        @DisplayName("Accepts new ORDER after substitution")
        void acceptsNewOrder() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Alice -> Charlie");
            engine.processLine("ORDER Charlie, Bob, Dan, Eve");
            engine.processLine("A,B,C,D"); // should work

            assertTrue(output().contains("Round 2"));
        }

        @Test
        @DisplayName("Rejects second substitution for same team")
        void rejectsSecondSubstitution() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Alice -> Charlie");
            engine.processLine("ORDER Charlie, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Bob -> Charlie"); // already used

            assertTrue(output().contains("already used"));
        }

        @Test
        @DisplayName("Injured archer's score persists")
        void injuredScorePersists() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D"); // Alice=5
            engine.processLine("SUBSTITUTE Alice -> Charlie");
            engine.processLine("ORDER Charlie, Bob, Dan, Eve");
            engine.processLine("A,B,C,D"); // Charlie=6, Alice no longer plays

            assertEquals(5, tournament.individualScore("Alice"));
            assertEquals(6, tournament.individualScore("Charlie"));
        }

        @Test
        @DisplayName("Rejects substitution with wrong reserve")
        void rejectsWrongReserve() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("SUBSTITUTE Alice -> Frank"); // Frank is Achni's reserve

            assertTrue(output().contains("not Gyrhuna's reserve"));
        }

        @Test
        @DisplayName("Rejects substitution before the first completed round")
        void rejectsSubstitutionBeforeFirstRound() {
            engine.processLine("SUBSTITUTE Alice -> Charlie");

            assertTrue(output().contains("between completed rounds"));
            assertFalse(tournament.teamByName("Gyrhuna").isSubstitutionUsed());
        }
    }

    // ---------------------------------------------------------------
    // EXPLAIN
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("EXPLAIN")
    class ExplainTests {

        @Test
        @DisplayName("Shows all points earned by team")
        void showsAllPoints() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("EXPLAIN Gyrhuna");

            String out = output();
            assertTrue(out.contains("Gyrhuna: 9 points after round 1"));
            assertTrue(out.contains("Alice"));
            assertTrue(out.contains("Bob"));
        }

        @Test
        @DisplayName("Shows correction annotation")
        void showsCorrectionAnnotation() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("CORRECTION Bob: A");
            engine.processLine("EXPLAIN Gyrhuna");

            String out = output();
            assertTrue(out.contains("corrected from B"));
        }

        @Test
        @DisplayName("Shows every accepted correction in the audit trail")
        void showsFullMultiCorrectionHistory() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");
            engine.processLine("CORRECTION Bob: A");
            engine.processLine("CORRECTION Bob: C");
            engine.processLine("EXPLAIN Gyrhuna");

            assertTrue(output().contains("corrections: B -> A -> C"));
        }

        @Test
        @DisplayName("Shows bonus line when applicable")
        void showsBonusLine() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,A,C,D"); // Alice and Bob both A → bonus
            engine.processLine("EXPLAIN Gyrhuna");

            String out = output();
            assertTrue(out.contains("Bonus"));
            assertTrue(out.contains("both hit A"));
        }

        @Test
        @DisplayName("Rejects EXPLAIN for unknown team")
        void rejectsUnknownTeam() {
            engine.processLine("EXPLAIN Unknown");
            assertTrue(output().contains("not a known team"));
        }
    }

    // ---------------------------------------------------------------
    // Winner detection
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Winner detection")
    class WinnerDetection {

        @Test
        @DisplayName("Declares winner when team reaches 60")
        void declaresWinnerAt60() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");

            // Play rounds until a team reaches 60
            // Round 1: A,A → 5+5+2=12
            // Round 2: A,A → 6+6+2=14, total=26
            // Round 3: A,A → 7+7+2=16, total=42
            // Round 4: A,A → 8+8+2=18, total=60
            engine.processLine("A,A,F,F");
            engine.processLine("A,A,F,F");
            engine.processLine("A,A,F,F");
            engine.processLine("A,A,F,F");

            engine.finalizeTournamentIfEligible();
            assertTrue(tournament.isFinished());
            assertEquals("Gyrhuna", tournament.winnerTeamName());
            assertTrue(output().contains("Game over. Gyrhuna won."));
        }

        @Test
        @DisplayName("Highest score wins when multiple teams reach 60")
        void highestScoreWins() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");

            // Both teams remain below 60 through round 4, then both qualify
            // in round 5. Gyrhuna's 74 must beat Achni's 71.
            engine.processLine("A,A,A,A"); // G:12, A:12
            engine.processLine("A,A,A,A"); // G:26, A:26
            engine.processLine("A,A,B,B"); // G:42, A:40
            engine.processLine("A,B,A,C"); // G:57, A:54
            engine.processLine("A,B,A,B"); // G:74, A:71

            engine.finalizeTournamentIfEligible();
            assertTrue(tournament.isFinished());
            assertEquals("Gyrhuna", tournament.winnerTeamName());
        }

        @Test
        @DisplayName("Reports a tie when qualified teams share the highest score")
        void reportsTieAtHighestScore() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,A,A,A");
            engine.processLine("A,A,A,A");
            engine.processLine("A,A,A,A");
            engine.processLine("A,A,A,A");

            engine.finalizeTournamentIfEligible();
            assertTrue(tournament.isFinished());
            assertEquals("Gyrhuna, Achni", tournament.winnerTeamName());
            assertTrue(output().contains("Tie between Gyrhuna and Achni at 60 points"));
        }

        @Test
        @DisplayName("Final-round correction can prevent a premature winner")
        void finalRoundCorrectionCanPreventPrematureWinner() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,A,F,F"); // 12
            engine.processLine("A,A,F,F"); // 26
            engine.processLine("A,A,F,F"); // 42
            engine.processLine("A,A,F,F"); // provisional 60

            assertFalse(tournament.isFinished());

            // The correction is valid because it occurs after round 4 and
            // before a later round starts. It removes both points and bonus.
            engine.processLine("CORRECTION Bob: B");
            assertEquals(57, tournament.teamScore("Gyrhuna"));

            assertFalse(engine.finalizeTournamentIfEligible());
            assertFalse(tournament.isFinished());
        }

        @Test
        @DisplayName("No winner if no team reaches 60")
        void noWinnerBelow60() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");

            assertFalse(tournament.isFinished());
        }

        @Test
        @DisplayName("Stops processing after winner declared")
        void stopsAfterWinner() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,A,F,F"); // 12
            engine.processLine("A,A,F,F"); // 26
            engine.processLine("A,A,F,F"); // 42
            engine.processLine("A,A,F,F"); // 60 → game over

            engine.finalizeTournamentIfEligible();
            int scoreAtWin = tournament.teamScore("Gyrhuna");
            engine.processLine("A,A,F,F"); // should be ignored

            assertEquals(scoreAtWin, tournament.teamScore("Gyrhuna"));
        }
    }

    // ---------------------------------------------------------------
    // Edge cases
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Edge cases")
    class EdgeCases {

        @Test
        @DisplayName("Both archers hit F — no bonus")
        void bothMissNoBonus() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("F,F,A,A");

            assertEquals(0, tournament.teamBonus("Gyrhuna"));
            assertEquals(0, tournament.teamScore("Gyrhuna"));
        }

        @Test
        @DisplayName("Blank lines are silently skipped")
        void blankLinesSkipped() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("");
            engine.processLine("   ");
            engine.processLine("A,B,C,D");

            assertEquals(2, tournament.currentRound()); // round 1 processed
        }

        @Test
        @DisplayName("Rejects round with trailing comma (broken tablet)")
        void rejectsTrailingComma() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D,"); // trailing comma = 5 values, expected 4

            assertTrue(output().contains("Rejected"));
            assertTrue(output().contains("Expected 4"));
            assertEquals(1, tournament.currentRound());
        }

        @Test
        @DisplayName("Multiple corrections to same round allowed")
        void multipleCorrections() {
            engine.processLine("ORDER Alice, Bob, Dan, Eve");
            engine.processLine("A,B,C,D");

            engine.processLine("CORRECTION Bob: A");   // B → A
            engine.processLine("CORRECTION Alice: B"); // A → B

            assertEquals(5, tournament.individualScore("Bob"));   // was B(4), now A(5)
            assertEquals(4, tournament.individualScore("Alice")); // was A(5), now B(4)
            // No bonus anymore (A and B are different now)
            assertEquals(0, tournament.teamBonus("Gyrhuna"));
        }
    }
}
