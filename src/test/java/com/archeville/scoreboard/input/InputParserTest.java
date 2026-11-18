package com.archeville.scoreboard.input;

import com.archeville.scoreboard.domain.Team;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests for {@link InputParser} and {@link Command} types.
 */
class InputParserTest {

    // ---------------------------------------------------------------
    // TEAMS block parsing
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("TEAMS block parsing")
    class TeamsBlock {

        @Test
        @DisplayName("Parses sample TEAMS block correctly")
        void parsesSampleTeams() {
            List<String> lines = List.of(
                    "TEAMS",
                    "Gyrhuna: János Diák, Süsü; reserve Ludas Matyi",
                    "Achni: Meilong, Tianlong; reserve Shenlong",
                    "Bathar: Pakhangba, Poubi Lai Paphal; reserve Nongpok",
                    "",
                    "ORDER something..."
            );

            InputParser.ParseResult result = InputParser.parseTeamsBlock(lines);

            assertEquals(3, result.teams().size());
            assertEquals(5, result.nextLineIndex()); // points to "ORDER ..."

            Team gyrhuna = result.teams().get(0);
            assertEquals("Gyrhuna", gyrhuna.name());
            assertEquals("János Diák", gyrhuna.archer1().name());
            assertEquals("Süsü", gyrhuna.archer2().name());
            assertEquals("Ludas Matyi", gyrhuna.reserve().name());
        }

        @Test
        @DisplayName("Handles team names with accented characters")
        void handlesUnicodeNames() {
            List<String> lines = List.of(
                    "TEAMS",
                    "Gyrhuna: János Diák, Süsü; reserve Ludas Matyi",
                    ""
            );

            InputParser.ParseResult result = InputParser.parseTeamsBlock(lines);
            Team team = result.teams().get(0);

            assertEquals("János Diák", team.archer1().name());
            assertEquals("Süsü", team.archer2().name());
        }

        @Test
        @DisplayName("Allows ORDER directly after the final team")
        void orderCanFollowTeamsWithoutBlankLine() {
            List<String> lines = List.of(
                    "TEAMS",
                    "Gyrhuna: Alice, Bob; reserve Cara",
                    "ORDER Alice, Bob"
            );

            InputParser.ParseResult result = InputParser.parseTeamsBlock(lines);

            assertEquals(1, result.teams().size());
            assertEquals(2, result.nextLineIndex());
        }

        @Test
        @DisplayName("Rejects missing TEAMS keyword")
        void rejectsMissingTeams() {
            List<String> lines = List.of("ORDER something");
            assertThrows(IllegalArgumentException.class,
                    () -> InputParser.parseTeamsBlock(lines));
        }
    }

    // ---------------------------------------------------------------
    // Line parsing
    // ---------------------------------------------------------------

    @Nested
    @DisplayName("Line parsing")
    class LineParsing {

        @Test
        @DisplayName("Blank line → Blank command")
        void blankLine() {
            assertInstanceOf(Command.Blank.class, InputParser.parseLine(""));
            assertInstanceOf(Command.Blank.class, InputParser.parseLine("   "));
            assertInstanceOf(Command.Blank.class, InputParser.parseLine(null));
        }

        @Test
        @DisplayName("ORDER line → Order command with archer names")
        void orderLine() {
            Command cmd = InputParser.parseLine(
                    "ORDER János Diák, Süsü, Meilong, Tianlong");

            assertInstanceOf(Command.Order.class, cmd);
            var order = (Command.Order) cmd;
            assertEquals(List.of("János Diák", "Süsü", "Meilong", "Tianlong"),
                    order.archerNames());
        }

        @Test
        @DisplayName("Command separators tolerate surrounding whitespace")
        void commandSeparatorsTolerateWhitespace() {
            var order = (Command.Order) InputParser.parseLine("ORDER Alice,Bob");
            var correction = (Command.Correction) InputParser.parseLine("CORRECTION Alice:A");
            var substitution = (Command.Substitution) InputParser.parseLine("SUBSTITUTE Alice->Cara");

            assertEquals(List.of("Alice", "Bob"), order.archerNames());
            assertEquals("A", correction.newCircle());
            assertEquals("Cara", substitution.replacement());
        }

        @Test
        @DisplayName("Round line → Round command with values")
        void roundLine() {
            Command cmd = InputParser.parseLine("A,B,C,D,E,F");

            assertInstanceOf(Command.Round.class, cmd);
            var round = (Command.Round) cmd;
            assertEquals(List.of("A", "B", "C", "D", "E", "F"), round.values());
        }

        @Test
        @DisplayName("CORRECTION line → Correction command")
        void correctionLine() {
            Command cmd = InputParser.parseLine("CORRECTION Süsü: A");

            assertInstanceOf(Command.Correction.class, cmd);
            var correction = (Command.Correction) cmd;
            assertEquals("Süsü", correction.archerName());
            assertEquals("A", correction.newCircle());
        }

        @Test
        @DisplayName("SUBSTITUTE line → Substitution command")
        void substituteLine() {
            Command cmd = InputParser.parseLine("SUBSTITUTE Tianlong -> Shenlong");

            assertInstanceOf(Command.Substitution.class, cmd);
            var sub = (Command.Substitution) cmd;
            assertEquals("Tianlong", sub.injured());
            assertEquals("Shenlong", sub.replacement());
        }

        @Test
        @DisplayName("EXPLAIN line → Explain command")
        void explainLine() {
            Command cmd = InputParser.parseLine("EXPLAIN Gyrhuna");

            assertInstanceOf(Command.Explain.class, cmd);
            var explain = (Command.Explain) cmd;
            assertEquals("Gyrhuna", explain.teamName());
        }

        @Test
        @DisplayName("Round values are trimmed")
        void roundValuesTrimmed() {
            var cmd = (Command.Round) InputParser.parseLine("A , B , C");
            assertEquals(List.of("A", "B", "C"), cmd.values());
        }
    }
}
