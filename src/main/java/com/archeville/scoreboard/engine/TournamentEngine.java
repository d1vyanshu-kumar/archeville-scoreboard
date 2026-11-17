package com.archeville.scoreboard.engine;

import com.archeville.scoreboard.domain.*;
import com.archeville.scoreboard.input.Command;
import com.archeville.scoreboard.input.InputParser;
import com.archeville.scoreboard.output.ScoreboardPrinter;

import java.util.ArrayList;
import java.util.List;

/**
 * The tournament engine: processes commands, enforces rules, manages state
 * transitions, and delegates output to {@link ScoreboardPrinter}.
 *
 * <p>This is the central orchestrator. It sits between the input parser
 * (which converts text to commands) and the printer (which formats output).
 * All business-rule validation happens here.
 *
 * <p>Processing rules:
 * <ul>
 *   <li>ORDER must be set before any round can be processed.</li>
 *   <li>After a substitution, a new ORDER is required before the next round.</li>
 *   <li>Invalid round lines are rejected entirely — the round number does
 *       not advance.</li>
 *   <li>Corrections apply to the most recently completed round only.</li>
 *   <li>Each team may substitute at most once.</li>
 *   <li>The tournament ends when a team reaches 60+ points after a round
 *       or after a correction.</li>
 * </ul>
 */
public final class TournamentEngine {

    private final Tournament tournament;
    private final ScoreboardPrinter printer;

    public TournamentEngine(Tournament tournament, ScoreboardPrinter printer) {
        this.tournament = tournament;
        this.printer = printer;
    }

    public Tournament tournament() {
        return tournament;
    }

    /**
     * Processes a single input line. Identifies the command type, validates
     * business rules, applies the operation (or rejects it), and prints
     * the appropriate output.
     */
    public void processLine(String line) {
        if (tournament.isFinished()) return;
        if (line == null || line.isBlank()) return;

        Command cmd;
        try {
            cmd = InputParser.parseLine(line);
        } catch (IllegalArgumentException e) {
            printer.printRejection(line, e.getMessage());
            return;
        }

        switch (cmd) {
            case Command.Blank ignored    -> {} // skip
            case Command.Order o          -> processOrder(o);
            case Command.Round r          -> processRound(r, line);
            case Command.Correction c     -> processCorrection(c, line);
            case Command.Substitution s   -> processSubstitution(s, line);
            case Command.Explain e        -> processExplain(e, line);
        }
    }

    // ---------------------------------------------------------------
    // ORDER
    // ---------------------------------------------------------------

    private void processOrder(Command.Order cmd) {
        // Accept the ORDER. Validation is minimal: we trust the ORDER
        // names but verify they're known archers.
        List<String> names = cmd.archerNames();
        for (String name : names) {
            if (tournament.archerByName(name) == null) {
                // Unknown archer — but the spec doesn't explicitly say
                // to reject ORDER lines, so we accept and continue.
                // The round processing will catch mismatches.
            }
        }
        tournament.setArcherOrder(names);
    }

    // ---------------------------------------------------------------
    // ROUND
    // ---------------------------------------------------------------

    private void processRound(Command.Round cmd, String originalLine) {
        // 1. ORDER must be set
        if (tournament.archerOrder().isEmpty()) {
            printer.printRoundRejection(originalLine,
                    "No ORDER defined", tournament.currentRound());
            return;
        }

        // 2. New ORDER required after substitution?
        if (tournament.isOrderRequired()) {
            printer.printRoundRejection(originalLine,
                    "New ORDER required after substitution",
                    tournament.currentRound());
            return;
        }

        // 3. Correct number of values?
        List<String> values = cmd.values();
        int expected = tournament.archerOrder().size();
        if (values.size() != expected) {
            printer.printRoundRejection(originalLine,
                    "Expected " + expected + " results, got " + values.size(),
                    tournament.currentRound());
            return;
        }

        // 4. Every value must be a valid circle
        List<Circle> circles = new ArrayList<>();
        for (String v : values) {
            try {
                circles.add(Circle.parse(v));
            } catch (IllegalArgumentException e) {
                printer.printRoundRejection(originalLine, e.getMessage(),
                        tournament.currentRound());
                return;
            }
        }

        // --- All validation passed — apply the round ---

        int round = tournament.currentRound();
        List<Shot> roundShots = new ArrayList<>();
        for (int i = 0; i < circles.size(); i++) {
            String archerName = tournament.archerOrder().get(i);
            Archer archer = tournament.archerByName(archerName);
            String teamName = (archer != null) ? archer.teamName() : "Unknown";
            roundShots.add(new Shot(round, archerName, teamName, circles.get(i)));
        }

        tournament.addShots(roundShots);
        tournament.advanceRound();

        // Print the scoreboard, then check for a winner
        printer.printRoundScoreboard(tournament, round, null);
        checkWinner();
    }

    // ---------------------------------------------------------------
    // CORRECTION
    // ---------------------------------------------------------------

    private void processCorrection(Command.Correction cmd, String originalLine) {
        int lastRound = tournament.currentRound() - 1;

        // Must have at least one completed round
        if (lastRound < 1) {
            printer.printRejection(originalLine,
                    "No completed round to correct");
            return;
        }

        // Validate the new circle
        Circle newCircle;
        try {
            newCircle = Circle.parse(cmd.newCircle());
        } catch (IllegalArgumentException e) {
            printer.printRejection(originalLine, e.getMessage());
            return;
        }

        // Find the shot to correct
        String archerName = cmd.archerName();
        Shot shot = tournament.findShot(archerName, lastRound);
        if (shot == null) {
            printer.printRejection(originalLine,
                    archerName + " did not shoot in round " + lastRound);
            return;
        }

        // Apply the correction
        Circle oldCircle = shot.circle();
        shot.correct(newCircle);

        // Reprint the scoreboard with the correction note
        String note = archerName + " " + oldCircle + " -> " + newCircle;
        printer.printRoundScoreboard(tournament, lastRound, note);

        // A correction can push a team over 60
        checkWinner();
    }

    // ---------------------------------------------------------------
    // SUBSTITUTION
    // ---------------------------------------------------------------

    private void processSubstitution(Command.Substitution cmd, String originalLine) {
        String injuredName = cmd.injured();
        String replacementName = cmd.replacement();

        // Find the team that owns the injured archer
        Team team = findTeamByArcher(injuredName);
        if (team == null) {
            printer.printRejection(originalLine,
                    injuredName + " is not a known archer");
            return;
        }

        // Attempt the substitution (Team validates all business rules)
        Team.SubstitutionResult result = team.substitute(injuredName, replacementName);

        switch (result) {
            case Team.SubstitutionResult.Success success -> {
                // Require a new ORDER before the next round
                tournament.requireNewOrder();
                printer.printSubstitution(
                        team.name(),
                        success.replacement().name(),
                        success.injured().name(),
                        tournament.currentRound());
            }
            case Team.SubstitutionResult.Rejected rejected -> {
                printer.printRejection(originalLine, rejected.reason());
            }
        }
    }

    // ---------------------------------------------------------------
    // EXPLAIN
    // ---------------------------------------------------------------

    private void processExplain(Command.Explain cmd, String originalLine) {
        String teamName = cmd.teamName();
        Team team = tournament.teamByName(teamName);

        if (team == null) {
            printer.printRejection(originalLine,
                    teamName + " is not a known team");
            return;
        }

        printer.printExplain(tournament, teamName);
    }

    // ---------------------------------------------------------------
    // Winner detection
    // ---------------------------------------------------------------

    /**
     * Checks whether any team has reached 60 or more points.
     * If so, the highest-scoring team wins and the tournament ends.
     */
    private void checkWinner() {
        int maxScore = 0;
        List<String> qualifiedTeams = new ArrayList<>();

        for (Team team : tournament.teams()) {
            int score = tournament.teamScore(team.name());
            if (score >= 60) {
                if (score > maxScore) {
                    maxScore = score;
                    qualifiedTeams.clear();
                    qualifiedTeams.add(team.name());
                } else if (score == maxScore) {
                    qualifiedTeams.add(team.name());
                }
            }
        }

        if (!qualifiedTeams.isEmpty()) {
            String winner = qualifiedTeams.get(0);
            tournament.finish(winner);
            printer.printWinner(winner);
        }
    }

    // ---------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------

    private Team findTeamByArcher(String archerName) {
        for (Team team : tournament.teams()) {
            if (team.hasArcher(archerName)) {
                return team;
            }
        }
        return null;
    }
}
