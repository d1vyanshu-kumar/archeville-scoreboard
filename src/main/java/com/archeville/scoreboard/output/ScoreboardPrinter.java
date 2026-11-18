package com.archeville.scoreboard.output;

import com.archeville.scoreboard.domain.*;
import com.archeville.scoreboard.scoring.ScoreCalculator;

import java.io.PrintStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Formats and prints all scoreboard output: round scoreboards, corrections,
 * explanations, rejections, substitutions, and winner announcements.
 *
 * <p>This class only handles presentation. It does not calculate scores or
 * make business decisions — those happen in the engine and scoring layers.
 */
public final class ScoreboardPrinter {

    private final PrintStream out;

    public ScoreboardPrinter(PrintStream out) {
        this.out = out;
    }

    // ---------------------------------------------------------------
    // Round scoreboard
    // ---------------------------------------------------------------

    /**
     * Prints the standard 3-section scoreboard: team scores, individual
     * scores, and bonus points.
     *
     * @param tournament     the current tournament state
     * @param round          the round number to display
     * @param correctionNote if non-null, appended to the header as
     *                       "(corrected: ...)"
     */
    public void printRoundScoreboard(Tournament tournament, int round,
                                     String correctionNote) {
        // Header
        if (correctionNote != null) {
            out.println("Round " + round + " (corrected: " + correctionNote + ")");
        } else {
            out.println("Round " + round);
        }

        // --- Team scores ---
        out.println("Team scores");
        out.println("-----------");
        for (Team team : tournament.teams()) {
            out.println(team.name() + ": " + tournament.teamScore(team.name()));
        }
        out.println();

        // --- Individual scores ---
        out.println("Individual scores");
        out.println("-----------------");
        for (String archerName : tournament.displayOrder()) {
            out.println(archerName + ": "
                    + tournament.individualScore(archerName));
        }
        out.println();

        // --- Bonus points ---
        out.println("Bonus points");
        out.println("------------");
        for (Team team : tournament.teams()) {
            out.println(team.name() + ": " + tournament.teamBonus(team.name()));
        }
        out.println();
    }

    // ---------------------------------------------------------------
    // EXPLAIN
    // ---------------------------------------------------------------

    /**
     * Prints a detailed scoring explanation for the given team.
     *
     * <p>Lists every arrow and bonus the team has earned, round by round,
     * including correction annotations.
     */
    public void printExplain(Tournament tournament, String teamName) {
        int lastRound = tournament.currentRound() - 1;
        int totalScore = tournament.teamScore(teamName);

        // Header
        if (lastRound < 1) {
            out.println(teamName + ": 0 points (no rounds played yet)");
            out.println();
            return;
        }
        out.println(teamName + ": " + totalScore
                + " points after round " + lastRound);

        // Find the longest archer name for column alignment
        Team team = tournament.teamByName(teamName);
        int maxNameLen = team.allParticipants().stream()
                .mapToInt(a -> a.name().length())
                .max().orElse(0);

        // Group shots by round (preserve insertion order)
        List<Shot> teamShots = tournament.shotsForTeam(teamName);
        Map<Integer, List<Shot>> shotsByRound = teamShots.stream()
                .collect(Collectors.groupingBy(Shot::round,
                        LinkedHashMap::new,
                        Collectors.toList()));

        for (var entry : shotsByRound.entrySet()) {
            int round = entry.getKey();
            List<Shot> roundShots = entry.getValue();

            // Print each arrow
            for (Shot shot : roundShots) {
                int points = ScoreCalculator.points(round, shot.circle());
                StringBuilder line = new StringBuilder();
                line.append(String.format("Round %d  %-" + maxNameLen + "s  %s  %d",
                        round, shot.archerName(), shot.circle(), points));
                if (shot.wasCorrected()) {
                    if (shot.circleHistory().size() == 2) {
                        line.append("  (corrected from ").append(shot.originalCircle()).append(")");
                    } else {
                        line.append("  (corrections: ")
                                .append(shot.circleHistory().stream()
                                        .map(Circle::name)
                                        .collect(Collectors.joining(" -> ")))
                                .append(")");
                    }
                }
                out.println(line);
            }

            // Print bonus if both archers hit the same scoring circle
            if (roundShots.size() == 2) {
                Circle c1 = roundShots.get(0).circle();
                Circle c2 = roundShots.get(1).circle();
                int bonus = ScoreCalculator.bonus(c1, c2);
                if (bonus > 0) {
                    // "Bonus" occupies the name + gap + circle columns
                    int bonusWidth = maxNameLen + 3; // name col + "  " + circle char
                    out.println(String.format("Round %d  %-" + bonusWidth
                            + "s  %d  (both hit %s)", round, "Bonus", bonus, c1));
                }
            }
        }
        out.println();
    }

    // ---------------------------------------------------------------
    // Rejections
    // ---------------------------------------------------------------

    /**
     * Prints a round rejection message with the "Waiting for round N again"
     * suffix.
     */
    public void printRoundRejection(String line, String reason, int round) {
        out.println("Rejected line \"" + line + "\": " + reason
                + ". Waiting for round " + round + " again.");
        out.println();
    }

    /**
     * Prints a generic rejection message (for corrections, substitutions,
     * or other non-round commands).
     */
    public void printRejection(String line, String reason) {
        out.println("Rejected line \"" + line + "\": " + reason + ".");
        out.println();
    }

    // ---------------------------------------------------------------
    // Substitution
    // ---------------------------------------------------------------

    /**
     * Prints the substitution confirmation message.
     */
    public void printSubstitution(String teamName, String replacement,
                                  String injured, int nextRound) {
        out.println(teamName + ": " + replacement + " replaces "
                + injured + " from round " + nextRound + ".");
        out.println();
    }

    // ---------------------------------------------------------------
    // Winner / end
    // ---------------------------------------------------------------

    /**
     * Prints the winner announcement. No trailing blank line — this is
     * the last line of output.
     */
    public void printWinner(String teamName) {
        out.println("Game over. " + teamName + " won.");
    }

    /**
     * Prints a tie announcement when multiple teams share the highest score.
     */
    public void printTie(List<String> teams, int score) {
        out.println("Game over. Tie between " + String.join(" and ", teams)
                + " at " + score + " points.");
    }

    /**
     * Prints when the input ends without any team reaching 60.
     */
    public void printNoWinner() {
        out.println("No winner yet.");
    }
}
