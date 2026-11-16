package com.archeville.scoreboard.scoring;

import com.archeville.scoreboard.domain.Circle;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link ScoreCalculator}.
 *
 * <p>These tests verify the scoring formula and bonus logic against
 * the specification and sample output.
 */
class ScoreCalculatorTest {

    // ---------------------------------------------------------------
    // Arrow point scoring
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Arrow points")
    class ArrowPoints {

        @ParameterizedTest(name = "Round {0}, Circle {1} → {2} points")
        @CsvSource({
                // Round 1: A=5, B=4, C=3, D=2, E=1, F=0
                "1, A, 5",
                "1, B, 4",
                "1, C, 3",
                "1, D, 2",
                "1, E, 1",
                "1, F, 0",

                // Round 2: A=6, B=5, C=4, D=3, E=2, F=0
                "2, A, 6",
                "2, B, 5",
                "2, C, 4",
                "2, D, 3",
                "2, E, 2",
                "2, F, 0",

                // Round 3: A=7, B=6, C=5, D=4, E=3, F=0
                "3, A, 7",
                "3, B, 6",
                "3, C, 5",
                "3, D, 4",
                "3, E, 3",
                "3, F, 0",

                // Round 4: A=8, B=7, C=6, D=5, E=4, F=0
                // (explicitly stated in the spec: "In round 4, A is worth 8 and E is worth 4")
                "4, A, 8",
                "4, B, 7",
                "4, C, 6",
                "4, D, 5",
                "4, E, 4",
                "4, F, 0",

                // Round 5: A=9, B=8, C=7, D=6, E=5, F=0
                "5, A, 9",
                "5, E, 5",
                "5, F, 0",

                // Higher rounds to verify the formula generalizes
                "10, A, 14",
                "10, E, 10",
        })
        void calculatesCorrectPoints(int round, Circle circle, int expected) {
            assertEquals(expected, ScoreCalculator.points(round, circle));
        }

        @Test
        @DisplayName("F is always 0 regardless of round")
        void fIsAlwaysZero() {
            for (int round = 1; round <= 20; round++) {
                assertEquals(0, ScoreCalculator.points(round, Circle.F),
                        "F should be 0 in round " + round);
            }
        }

        @Test
        @DisplayName("Rejects round < 1")
        void rejectsInvalidRound() {
            assertThrows(IllegalArgumentException.class,
                    () -> ScoreCalculator.points(0, Circle.A));
            assertThrows(IllegalArgumentException.class,
                    () -> ScoreCalculator.points(-1, Circle.A));
        }
    }

    // ---------------------------------------------------------------
    // Same-circle bonus
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Same-circle bonus")
    class Bonus {

        @Test
        @DisplayName("Same scoring circle → 2 bonus points")
        void sameScoringCircleGivesBonus() {
            assertEquals(2, ScoreCalculator.bonus(Circle.A, Circle.A));
            assertEquals(2, ScoreCalculator.bonus(Circle.B, Circle.B));
            assertEquals(2, ScoreCalculator.bonus(Circle.C, Circle.C));
            assertEquals(2, ScoreCalculator.bonus(Circle.D, Circle.D));
            assertEquals(2, ScoreCalculator.bonus(Circle.E, Circle.E));
        }

        @Test
        @DisplayName("Different circles → no bonus")
        void differentCirclesNoBonus() {
            assertEquals(0, ScoreCalculator.bonus(Circle.A, Circle.B));
            assertEquals(0, ScoreCalculator.bonus(Circle.B, Circle.A));
            assertEquals(0, ScoreCalculator.bonus(Circle.A, Circle.E));
            assertEquals(0, ScoreCalculator.bonus(Circle.D, Circle.C));
        }

        @Test
        @DisplayName("Both miss (F + F) → no bonus")
        void bothMissNoBonus() {
            assertEquals(0, ScoreCalculator.bonus(Circle.F, Circle.F));
        }

        @Test
        @DisplayName("One miss and one hit → no bonus")
        void oneMissNoBonus() {
            assertEquals(0, ScoreCalculator.bonus(Circle.A, Circle.F));
            assertEquals(0, ScoreCalculator.bonus(Circle.F, Circle.A));
        }
    }

    // ---------------------------------------------------------------
    // Sample verification
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Sample output verification")
    class SampleVerification {

        @Test
        @DisplayName("Round 1 sample scores match")
        void round1SampleScores() {
            // ORDER: János Diák, Süsü, Meilong, Tianlong, Pakhangba, Poubi Lai Paphal
            // Round 1: A, B, C, D, E, F

            // Gyrhuna: János=A(5), Süsü=B(4) → team=9, bonus=0
            assertEquals(5, ScoreCalculator.points(1, Circle.A));
            assertEquals(4, ScoreCalculator.points(1, Circle.B));
            assertEquals(0, ScoreCalculator.bonus(Circle.A, Circle.B));

            // Achni: Meilong=C(3), Tianlong=D(2) → team=5, bonus=0
            assertEquals(3, ScoreCalculator.points(1, Circle.C));
            assertEquals(2, ScoreCalculator.points(1, Circle.D));
            assertEquals(0, ScoreCalculator.bonus(Circle.C, Circle.D));

            // Bathar: Pakhangba=E(1), Poubi=F(0) → team=1, bonus=0
            assertEquals(1, ScoreCalculator.points(1, Circle.E));
            assertEquals(0, ScoreCalculator.points(1, Circle.F));
            assertEquals(0, ScoreCalculator.bonus(Circle.E, Circle.F));
        }

        @Test
        @DisplayName("Round 2 sample scores match")
        void round2SampleScores() {
            // Round 2: A, B, C, D, E, F
            // Gyrhuna: János=A(6), Süsü=B(5) → round score=11, bonus=0
            assertEquals(6, ScoreCalculator.points(2, Circle.A));
            assertEquals(5, ScoreCalculator.points(2, Circle.B));
            assertEquals(0, ScoreCalculator.bonus(Circle.A, Circle.B));
        }

        @Test
        @DisplayName("After correction Süsü B→A in round 2, bonus appears")
        void round2CorrectionCreatesBonus() {
            // After correction: Süsü now A instead of B
            // Both hit A → bonus = 2
            assertEquals(6, ScoreCalculator.points(2, Circle.A));
            assertEquals(2, ScoreCalculator.bonus(Circle.A, Circle.A));
            // Gyrhuna total after correction: 5+4+6+6+2 = 23 ✓
        }
    }
}
