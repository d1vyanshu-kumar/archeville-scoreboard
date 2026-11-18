package com.archeville.scoreboard;

import com.archeville.scoreboard.domain.Tournament;
import com.archeville.scoreboard.engine.TournamentEngine;
import com.archeville.scoreboard.input.InputParser;
import com.archeville.scoreboard.output.ScoreboardPrinter;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * Entry point for the Archeville Super-Archy Tournament Scoreboard.
 *
 * <p>Reads tournament input from a file (passed as argument) or from
 * standard input, processes it line by line, and prints the scoreboard
 * to standard output.
 *
 * <p>Usage:
 * <pre>
 *   java -jar archeville-scoreboard.jar samples/sample-input.txt
 *   cat samples/sample-input.txt | java -jar archeville-scoreboard.jar
 * </pre>
 */
public class Main {

    public static void main(String[] args) {
        try {
            List<String> lines = readLines(args);

            // 1. Parse the TEAMS block → create the Tournament
            InputParser.ParseResult teamsResult = InputParser.parseTeamsBlock(lines);
            Tournament tournament = new Tournament(teamsResult.teams());

            // 2. Create the engine and printer
            PrintStream out = new PrintStream(System.out, true, StandardCharsets.UTF_8);
            ScoreboardPrinter printer = new ScoreboardPrinter(out);
            TournamentEngine engine = new TournamentEngine(tournament, printer);

            // 3. Process every remaining line
            for (int i = teamsResult.nextLineIndex(); i < lines.size(); i++) {
                engine.processLine(lines.get(i));
                if (tournament.isFinished()) {
                    break;
                }
            }

            // 4. Finalize a provisional winner after all final-round
            // correction commands have been processed.
            engine.finalizeTournamentIfEligible();

            // 5. If input ended without a winner
            if (!tournament.isFinished()) {
                printer.printNoWinner();
            }
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }

    /**
     * Reads all input lines from a file (first arg) or stdin.
     */
    private static List<String> readLines(String[] args) throws IOException {
        if (args.length > 0) {
            return Files.readAllLines(Path.of(args[0]), StandardCharsets.UTF_8);
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            return reader.lines().toList();
        }
    }
}
