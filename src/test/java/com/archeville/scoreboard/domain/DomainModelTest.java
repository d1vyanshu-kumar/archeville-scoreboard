package com.archeville.scoreboard.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for the domain model: Circle, Shot, Archer, and Team.
 */
class DomainModelTest {

    // ---------------------------------------------------------------
    // Circle parsing
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Circle.parse")
    class CircleParsing {

        @ParameterizedTest(name = "\"{0}\" → valid circle")
        @ValueSource(strings = {"A", "B", "C", "D", "E", "F"})
        void parsesValidCircles(String input) {
            Circle circle = Circle.parse(input);
            assertNotNull(circle);
            assertEquals(input, circle.name());
        }

        @Test
        @DisplayName("Trims whitespace")
        void trimsWhitespace() {
            assertEquals(Circle.A, Circle.parse(" A "));
            assertEquals(Circle.F, Circle.parse("F "));
        }

        @ParameterizedTest(name = "\"{0}\" → rejected")
        @ValueSource(strings = {"G", "a", "Z", "1", "", "AB"})
        void rejectsInvalidInput(String input) {
            assertThrows(IllegalArgumentException.class, () -> Circle.parse(input));
        }

        @Test
        @DisplayName("F is not a scoring circle")
        void fIsNotScoring() {
            assertFalse(Circle.F.isScoring());
        }

        @Test
        @DisplayName("A through E are scoring circles")
        void aToEAreScoring() {
            assertTrue(Circle.A.isScoring());
            assertTrue(Circle.B.isScoring());
            assertTrue(Circle.C.isScoring());
            assertTrue(Circle.D.isScoring());
            assertTrue(Circle.E.isScoring());
        }
    }

    // ---------------------------------------------------------------
    // Shot corrections
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Shot correction")
    class ShotCorrection {

        @Test
        @DisplayName("New shot has no correction history")
        void newShotIsNotCorrected() {
            Shot shot = new Shot(1, "Rahul", "India", Circle.B);

            assertFalse(shot.wasCorrected());
            assertNull(shot.originalCircle());
            assertEquals(Circle.B, shot.circle());
        }

        @Test
        @DisplayName("Correction updates circle and preserves original")
        void correctionUpdatesAndPreserves() {
            Shot shot = new Shot(2, "Süsü", "Gyrhuna", Circle.B);
            shot.correct(Circle.A);

            assertTrue(shot.wasCorrected());
            assertEquals(Circle.A, shot.circle());
            assertEquals(Circle.B, shot.originalCircle());
        }

        @Test
        @DisplayName("Double correction preserves first original")
        void doubleCorrectionPreservesFirstOriginal() {
            Shot shot = new Shot(1, "Rahul", "India", Circle.C);

            shot.correct(Circle.B); // C → B, originalCircle = C
            shot.correct(Circle.A); // B → A, originalCircle still = C

            assertEquals(Circle.A, shot.circle());
            assertEquals(Circle.C, shot.originalCircle());
            assertEquals(java.util.List.of(Circle.C, Circle.B, Circle.A),
                    shot.circleHistory());
        }
    }

    // ---------------------------------------------------------------
    // Tournament roster validation
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Tournament roster validation")
    class TournamentRosterValidation {

        @Test
        @DisplayName("Rejects duplicate team names")
        void rejectsDuplicateTeamNames() {
            Team first = new Team("Same",
                    new Archer("Alice", "Same"), new Archer("Bob", "Same"),
                    new Archer("Cara", "Same"));
            Team second = new Team("Same",
                    new Archer("Dan", "Same"), new Archer("Eve", "Same"),
                    new Archer("Finn", "Same"));

            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> new Tournament(java.util.List.of(first, second)));
            assertEquals("Duplicate team name: Same", exception.getMessage());
        }

        @Test
        @DisplayName("Rejects archer names reused across teams")
        void rejectsDuplicateArcherNames() {
            Team first = new Team("First",
                    new Archer("Alex", "First"), new Archer("Bob", "First"),
                    new Archer("Cara", "First"));
            Team second = new Team("Second",
                    new Archer("Alex", "Second"), new Archer("Dan", "Second"),
                    new Archer("Eve", "Second"));

            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                    () -> new Tournament(java.util.List.of(first, second)));
            assertEquals("Duplicate archer name: Alex", exception.getMessage());
        }
    }

    // ---------------------------------------------------------------
    // Team substitution
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Team substitution")
    class TeamSubstitution {

        private Team createTestTeam() {
            return new Team("India",
                    new Archer("Rahul", "India"),
                    new Archer("Amit", "India"),
                    new Archer("Vikram", "India"));
        }

        @Test
        @DisplayName("Valid substitution replaces active archer")
        void validSubstitution() {
            Team team = createTestTeam();

            var result = team.substitute("Rahul", "Vikram");

            assertInstanceOf(Team.SubstitutionResult.Success.class, result);
            var success = (Team.SubstitutionResult.Success) result;
            assertEquals("Rahul", success.injured().name());
            assertEquals("Vikram", success.replacement().name());

            assertTrue(team.isActive("Vikram"));
            assertFalse(team.isActive("Rahul"));
            assertTrue(team.isActive("Amit")); // unchanged
            assertTrue(team.isSubstitutionUsed());
        }

        @Test
        @DisplayName("Injured archer remains in allParticipants")
        void injuredArcherRemains() {
            Team team = createTestTeam();
            team.substitute("Rahul", "Vikram");

            var participants = team.allParticipants();
            assertTrue(participants.stream().anyMatch(a -> a.name().equals("Rahul")));
            assertTrue(participants.stream().anyMatch(a -> a.name().equals("Vikram")));
        }

        @Test
        @DisplayName("Second substitution is rejected")
        void secondSubstitutionRejected() {
            Team team = createTestTeam();
            team.substitute("Rahul", "Vikram");

            var result = team.substitute("Amit", "Vikram");
            assertInstanceOf(Team.SubstitutionResult.Rejected.class, result);
        }

        @Test
        @DisplayName("Wrong reserve is rejected")
        void wrongReserveRejected() {
            Team team = createTestTeam();

            var result = team.substitute("Rahul", "UnknownPerson");
            assertInstanceOf(Team.SubstitutionResult.Rejected.class, result);
        }

        @Test
        @DisplayName("Inactive archer substitution is rejected")
        void inactiveArcherRejected() {
            Team team = createTestTeam();

            var result = team.substitute("Vikram", "Vikram");
            assertInstanceOf(Team.SubstitutionResult.Rejected.class, result);
        }
    }

    // ---------------------------------------------------------------
    // Tournament score computation
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Tournament score computation")
    class TournamentScores {

        private Tournament createSampleTournament() {
            Team gyrhuna = new Team("Gyrhuna",
                    new Archer("János Diák", "Gyrhuna"),
                    new Archer("Süsü", "Gyrhuna"),
                    new Archer("Ludas Matyi", "Gyrhuna"));

            Team achni = new Team("Achni",
                    new Archer("Meilong", "Achni"),
                    new Archer("Tianlong", "Achni"),
                    new Archer("Shenlong", "Achni"));

            return new Tournament(java.util.List.of(gyrhuna, achni));
        }

        @Test
        @DisplayName("Round 1 sample: Gyrhuna = 9, Achni = 5")
        void round1TeamScores() {
            Tournament t = createSampleTournament();

            // Round 1: János=A, Süsü=B, Meilong=C, Tianlong=D
            t.addShots(java.util.List.of(
                    new Shot(1, "János Diák", "Gyrhuna", Circle.A),
                    new Shot(1, "Süsü", "Gyrhuna", Circle.B),
                    new Shot(1, "Meilong", "Achni", Circle.C),
                    new Shot(1, "Tianlong", "Achni", Circle.D)
            ));

            assertEquals(9, t.teamScore("Gyrhuna"));
            assertEquals(5, t.teamScore("Achni"));
            assertEquals(5, t.individualScore("János Diák"));
            assertEquals(4, t.individualScore("Süsü"));
            assertEquals(3, t.individualScore("Meilong"));
            assertEquals(2, t.individualScore("Tianlong"));
            assertEquals(0, t.teamBonus("Gyrhuna"));
            assertEquals(0, t.teamBonus("Achni"));
        }

        @Test
        @DisplayName("Correction creates bonus")
        void correctionCreatesBonus() {
            Tournament t = createSampleTournament();

            // Round 1: both different
            Shot janosShot = new Shot(1, "János Diák", "Gyrhuna", Circle.A);
            Shot susuShot = new Shot(1, "Süsü", "Gyrhuna", Circle.B);
            t.addShots(java.util.List.of(janosShot, susuShot));

            assertEquals(0, t.teamBonus("Gyrhuna"));

            // Correct Süsü from B to A
            susuShot.correct(Circle.A);

            // Now both hit A → bonus = 2
            assertEquals(2, t.teamBonus("Gyrhuna"));
            // Individual: János=5, Süsü=5 (was 4, now 5)
            assertEquals(5, t.individualScore("János Diák"));
            assertEquals(5, t.individualScore("Süsü"));
            // Team: 5 + 5 + 2 = 12
            assertEquals(12, t.teamScore("Gyrhuna"));
        }

        @Test
        @DisplayName("Injured archer's score persists after substitution")
        void injuredArcherScorePersists() {
            Tournament t = createSampleTournament();

            // Round 1: Tianlong scores
            t.addShots(java.util.List.of(
                    new Shot(1, "Meilong", "Achni", Circle.A),
                    new Shot(1, "Tianlong", "Achni", Circle.B)
            ));

            assertEquals(4, t.individualScore("Tianlong"));

            // Substitute Tianlong → Shenlong
            Team achni = t.teamByName("Achni");
            achni.substitute("Tianlong", "Shenlong");

            // Tianlong's score still counts
            assertEquals(4, t.individualScore("Tianlong"));
            assertEquals(9, t.teamScore("Achni"));

            // Round 2: Shenlong shoots instead
            t.addShots(java.util.List.of(
                    new Shot(2, "Meilong", "Achni", Circle.A),
                    new Shot(2, "Shenlong", "Achni", Circle.A)
            ));

            assertEquals(4, t.individualScore("Tianlong")); // unchanged
            assertEquals(6, t.individualScore("Shenlong"));
            assertEquals(11, t.individualScore("Meilong")); // round1: 5, round2: 6
            // Team total: Meilong(5+6) + Tianlong(4) + Shenlong(6) + bonus(2) = 23
            assertEquals(23, t.teamScore("Achni"));
        }
    }
}
