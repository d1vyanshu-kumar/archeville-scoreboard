package com.archeville.scoreboard.engine;

import com.archeville.scoreboard.domain.*;
import com.archeville.scoreboard.input.Command;
import com.archeville.scoreboard.input.InputParser;
import com.archeville.scoreboard.output.ScoreboardPrinter;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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
 *   <li>Substitutions occur only between completed rounds, and each team may
 *       substitute at most once.</li>
 *   <li>A score of 60+ is provisional while corrections for that completed
 *       round are still possible. The tournament is finalized at end of input
 *       or immediately before another round would begin.</li>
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
     * Finalizes the tournament once there are no more between-round commands
     * to process. Call this once after the last input line.
     *
     * <p>This gives judges an opportunity to correct the final round before a
     * winner is announced.
     *
     * @return {@code true} if the tournament is now finished
     */
    public boolean finalizeTournamentIfEligible() {
        if (tournament.isFinished()) {
            return true;
        }

        WinningTeams winners = findQualifyingTeams();
        if (winners.teamNames().isEmpty()) {
            return false;
        }

        if (winners.teamNames().size() == 1) {
            String winner = winners.teamNames().getFirst();
            tournament.finish(winner);
            printer.printWinner(winner);
        } else {
            String tiedNames = String.join(", ", winners.teamNames());
            tournament.finish(tiedNames);
            printer.printTie(winners.teamNames(), winners.score());
        }
        return true;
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

        // A completed round may still be corrected. Once a subsequent round
        // arrives, that correction window has closed, so declare the winner
        // instead of accepting another round.
        if (cmd instanceof Command.Round && hasQualifyingTeam()) {
            finalizeTournamentIfEligible();
            return;
        }

        switch (cmd) {
            case Command.Blank ignored    -> {} // skip
            case Command.Order o          -> processOrder(o, line);
            case Command.Round r          -> processRound(r, line);
            case Command.Correction c     -> processCorrection(c, line);
            case Command.Substitution s   -> processSubstitution(s, line);
            case Command.Explain e        -> processExplain(e, line);
        }
    }

    // ---------------------------------------------------------------
    // ORDER
    // ---------------------------------------------------------------

    private void processOrder(Command.Order cmd, String originalLine) {
        List<String> names = cmd.archerNames();

        // 1. Count expected: every team contributes exactly 2 active archers
        int expectedCount = tournament.teams().size() * 2;
        if (names.size() != expectedCount) {
            printer.printRejection(originalLine,
                    "ORDER must list exactly " + expectedCount + " active archers, got " + names.size());
            return;
        }

        // 2. Check for duplicates
        Set<String> seen = new HashSet<>();
        for (String name : names) {
            if (!seen.add(name)) {
                printer.printRejection(originalLine,
                        "Duplicate archer in ORDER: " + name);
                return;
            }
        }

        // 3. Every name must be a currently active archer
        for (String name : names) {
            Archer archer = tournament.archerByName(name);
            if (archer == null) {
                printer.printRejection(originalLine,
                        name + " is not a known archer");
                return;
            }
            // Find the team this archer belongs to
            Team team = tournament.teamByName(archer.teamName());
            if (team == null) {
                printer.printRejection(originalLine,
                        name + " is not a known archer");
                return;
            }
            if (!team.isActive(name)) {
                printer.printRejection(originalLine,
                        name + " is not an active archer");
                return;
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

        // Print the scoreboard. Winner finalization is deferred until no
        // further correction can apply to this round.
        printer.printRoundScoreboard(tournament, round, null);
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

    }

    // ---------------------------------------------------------------
    // SUBSTITUTION
    // ---------------------------------------------------------------

    private void processSubstitution(Command.Substitution cmd, String originalLine) {
        if (tournament.currentRound() == 1) {
            printer.printRejection(originalLine,
                    "A substitution can only be made between completed rounds");
            return;
        }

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

    private boolean hasQualifyingTeam() {
        return !findQualifyingTeams().teamNames().isEmpty();
    }

    /**
     * Finds every team that shares the highest qualifying score. A team must
     * have reached 60 points to qualify.
     */
    private WinningTeams findQualifyingTeams() {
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

        return new WinningTeams(qualifiedTeams, maxScore);
    }

    private record WinningTeams(List<String> teamNames, int score) {}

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
