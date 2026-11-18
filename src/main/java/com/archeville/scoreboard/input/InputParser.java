package com.archeville.scoreboard.input;

import com.archeville.scoreboard.domain.Archer;
import com.archeville.scoreboard.domain.Team;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Parses tournament input lines into typed {@link Command} objects and
 * {@link Team} definitions.
 *
 * <p>This parser is stateless — it does not track round numbers or tournament
 * state. It only converts raw text into structured data. All validation of
 * business rules happens in the engine.
 */
public final class InputParser {

    private InputParser() {} // utility class

    /**
     * Parses the TEAMS block from the input lines.
     *
     * <p>Format:
     * <pre>
     * TEAMS
     * TeamName: Archer1, Archer2; reserve ReserveName
     * ...
     * (a blank line or the first ORDER line ends the block)
     * </pre>
     *
     * @param lines all input lines
     * @return teams and the index of the next line after the block
     */
    public static ParseResult parseTeamsBlock(List<String> lines) {
        int i = 0;

        // Skip until "TEAMS"
        while (i < lines.size() && !lines.get(i).trim().equals("TEAMS")) {
            i++;
        }
        if (i >= lines.size()) {
            throw new IllegalArgumentException("No TEAMS block found in input");
        }
        i++; // skip the "TEAMS" line itself

        List<Team> teams = new ArrayList<>();
        while (i < lines.size() && !lines.get(i).isBlank()
                && !isOrderLine(lines.get(i))) {
            teams.add(parseTeamLine(lines.get(i)));
            i++;
        }

        // Skip trailing blank lines after the TEAMS block
        while (i < lines.size() && lines.get(i).isBlank()) {
            i++;
        }

        if (teams.isEmpty()) {
            throw new IllegalArgumentException("TEAMS block contains no teams");
        }

        return new ParseResult(teams, i);
    }

    /**
     * Parses a single team definition line.
     *
     * <p>Format: {@code "Gyrhuna: János Diák, Süsü; reserve Ludas Matyi"}
     */
    static Team parseTeamLine(String line) {
        int colonIndex = line.indexOf(':');
        if (colonIndex < 0) {
            throw new IllegalArgumentException("Invalid team line: " + line);
        }

        String teamName = line.substring(0, colonIndex).trim();
        String rest = line.substring(colonIndex + 1).trim();

        String[] reserveSplit = rest.split("\\s*;\\s*reserve\\s+", -1);
        if (reserveSplit.length != 2) {
            throw new IllegalArgumentException(
                    "Invalid team line (missing '; reserve '): " + line);
        }

        String[] archerNames = reserveSplit[0].split("\\s*,\\s*", -1);
        if (archerNames.length != 2) {
            throw new IllegalArgumentException(
                    "Expected 2 archers, got " + archerNames.length + ": " + line);
        }

        String reserveName = reserveSplit[1].trim();

        return new Team(teamName,
                new Archer(archerNames[0].trim(), teamName),
                new Archer(archerNames[1].trim(), teamName),
                new Archer(reserveName, teamName));
    }

    /**
     * Parses a single input line into a {@link Command}.
     *
     * <p>Identification rules:
     * <ul>
     *   <li>Blank → {@code Blank}</li>
     *   <li>{@code "ORDER ..."} → {@code Order}</li>
     *   <li>{@code "CORRECTION ..."} → {@code Correction}</li>
     *   <li>{@code "SUBSTITUTE ..."} → {@code Substitution}</li>
     *   <li>{@code "EXPLAIN ..."} → {@code Explain}</li>
     *   <li>Anything else → {@code Round} (comma-separated values)</li>
     * </ul>
     */
    public static Command parseLine(String line) {
        if (line == null || line.isBlank()) {
            return new Command.Blank();
        }

        String trimmed = line.trim();

        if (trimmed.equals("ORDER")) {
            throw new IllegalArgumentException("Invalid ORDER format: " + line);
        }
        if (trimmed.startsWith("ORDER ")) {
            return parseOrder(trimmed);
        }
        if (trimmed.equals("CORRECTION")) {
            throw new IllegalArgumentException("Invalid correction format: " + line);
        }
        if (trimmed.startsWith("CORRECTION ")) {
            return parseCorrection(trimmed);
        }
        if (trimmed.equals("SUBSTITUTE")) {
            throw new IllegalArgumentException("Invalid substitution format: " + line);
        }
        if (trimmed.startsWith("SUBSTITUTE ")) {
            return parseSubstitution(trimmed);
        }
        if (trimmed.equals("EXPLAIN")) {
            throw new IllegalArgumentException("Invalid EXPLAIN format: " + line);
        }
        if (trimmed.startsWith("EXPLAIN ")) {
            return parseExplain(trimmed);
        }

        // Default: treat as a round line (comma-separated circle values)
        return parseRound(trimmed);
    }

    // --- Private parsing helpers ---

    private static Command.Order parseOrder(String line) {
        // "ORDER János Diák, Süsü, Meilong, ..."
        String namesPart = line.substring("ORDER ".length());
        List<String> names = Arrays.stream(namesPart.split("\\s*,\\s*", -1))
                .map(String::trim)
                .toList();
        return new Command.Order(names);
    }

    private static Command.Correction parseCorrection(String line) {
        // "CORRECTION Süsü: A"
        String rest = line.substring("CORRECTION ".length());
        int colonIndex = rest.lastIndexOf(':');
        if (colonIndex < 0) {
            throw new IllegalArgumentException("Invalid correction format: " + line);
        }
        String archerName = rest.substring(0, colonIndex).trim();
        String circle = rest.substring(colonIndex + 1).trim();
        return new Command.Correction(archerName, circle);
    }

    private static Command.Substitution parseSubstitution(String line) {
        // "SUBSTITUTE Tianlong -> Shenlong"
        String rest = line.substring("SUBSTITUTE ".length());
        String[] parts = rest.split("\\s*->\\s*", -1);
        if (parts.length != 2) {
            throw new IllegalArgumentException("Invalid substitution format: " + line);
        }
        return new Command.Substitution(parts[0].trim(), parts[1].trim());
    }

    private static Command.Explain parseExplain(String line) {
        // "EXPLAIN Gyrhuna"
        String teamName = line.substring("EXPLAIN ".length()).trim();
        return new Command.Explain(teamName);
    }

    private static Command.Round parseRound(String line) {
        // "A,B,C,D,E,F"
        // Use split limit -1 to preserve trailing empty strings from broken tablets
        List<String> values = Arrays.stream(line.split(",", -1))
                .map(String::trim)
                .toList();
        return new Command.Round(values);
    }

    private static boolean isOrderLine(String line) {
        String trimmed = line.trim();
        return trimmed.equals("ORDER") || trimmed.startsWith("ORDER ");
    }

    /**
     * Result of parsing the TEAMS block.
     */
    public record ParseResult(List<Team> teams, int nextLineIndex) {}
}
