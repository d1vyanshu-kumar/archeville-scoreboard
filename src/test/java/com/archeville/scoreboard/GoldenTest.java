package com.archeville.scoreboard;

import com.archeville.scoreboard.domain.Tournament;
import com.archeville.scoreboard.engine.TournamentEngine;
import com.archeville.scoreboard.input.InputParser;
import com.archeville.scoreboard.output.ScoreboardPrinter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Golden test: runs the complete sample input and compares the output
 * to the expected sample output, character by character.
 *
 * <p>This is the most important test. If this passes, the entire
 * tournament logic — scoring, corrections, substitutions, rejections,
 * explanations, and winner detection — is working correctly for the
 * supplied scenario.
 */
class GoldenTest {

    @Test
    @DisplayName("Sample input produces exact sample output")
    void sampleInputProducesExpectedOutput() throws Exception {
        // Read the sample input
        List<String> inputLines = Files.readAllLines(
                Path.of("samples/sample-input.txt"), StandardCharsets.UTF_8);

        // Read the expected output
        String expectedOutput = Files.readString(
                Path.of("samples/sample-output.txt"), StandardCharsets.UTF_8);

        // Run the tournament
        InputParser.ParseResult teamsResult = InputParser.parseTeamsBlock(inputLines);
        Tournament tournament = new Tournament(teamsResult.teams());

        ByteArrayOutputStream outputBuffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(outputBuffer, true, StandardCharsets.UTF_8);
        ScoreboardPrinter printer = new ScoreboardPrinter(out);
        TournamentEngine engine = new TournamentEngine(tournament, printer);

        for (int i = teamsResult.nextLineIndex(); i < inputLines.size(); i++) {
            engine.processLine(inputLines.get(i));
            if (tournament.isFinished()) break;
        }
        engine.finalizeTournamentIfEligible();

        // Compare
        String actualOutput = outputBuffer.toString(StandardCharsets.UTF_8);

        // Normalize line endings for cross-platform comparison
        String normalizedExpected = expectedOutput.replace("\r\n", "\n").trim();
        String normalizedActual = actualOutput.replace("\r\n", "\n").trim();

        assertEquals(normalizedExpected, normalizedActual,
                "Output does not match expected sample output");
    }

    @Test
    @DisplayName("Tournament declares Gyrhuna as winner")
    void gyrhanaWins() throws Exception {
        List<String> inputLines = Files.readAllLines(
                Path.of("samples/sample-input.txt"), StandardCharsets.UTF_8);

        InputParser.ParseResult teamsResult = InputParser.parseTeamsBlock(inputLines);
        Tournament tournament = new Tournament(teamsResult.teams());

        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        ScoreboardPrinter printer = new ScoreboardPrinter(
                new PrintStream(sink, true, StandardCharsets.UTF_8));
        TournamentEngine engine = new TournamentEngine(tournament, printer);

        for (int i = teamsResult.nextLineIndex(); i < inputLines.size(); i++) {
            engine.processLine(inputLines.get(i));
            if (tournament.isFinished()) break;
        }
        engine.finalizeTournamentIfEligible();

        assertTrue(tournament.isFinished());
        assertEquals("Gyrhuna", tournament.winnerTeamName());
        assertEquals(66, tournament.teamScore("Gyrhuna"));
        assertEquals(62, tournament.teamScore("Achni"));
        assertEquals(35, tournament.teamScore("Bathar"));
    }

    @Test
    @DisplayName("Individual scores are correct at end of tournament")
    void individualScoresCorrect() throws Exception {
        List<String> inputLines = Files.readAllLines(
                Path.of("samples/sample-input.txt"), StandardCharsets.UTF_8);

        InputParser.ParseResult teamsResult = InputParser.parseTeamsBlock(inputLines);
        Tournament tournament = new Tournament(teamsResult.teams());

        ByteArrayOutputStream sink = new ByteArrayOutputStream();
        ScoreboardPrinter printer = new ScoreboardPrinter(
                new PrintStream(sink, true, StandardCharsets.UTF_8));
        TournamentEngine engine = new TournamentEngine(tournament, printer);

        for (int i = teamsResult.nextLineIndex(); i < inputLines.size(); i++) {
            engine.processLine(inputLines.get(i));
            if (tournament.isFinished()) break;
        }
        engine.finalizeTournamentIfEligible();

        assertEquals(34, tournament.individualScore("János Diák"));
        assertEquals(30, tournament.individualScore("Süsü"));
        assertEquals(31, tournament.individualScore("Meilong"));
        assertEquals(12, tournament.individualScore("Tianlong"));   // injured, score frozen
        assertEquals(15, tournament.individualScore("Shenlong"));   // reserve, started at 0
        assertEquals(17, tournament.individualScore("Pakhangba"));
        assertEquals(14, tournament.individualScore("Poubi Lai Paphal"));
    }
}
