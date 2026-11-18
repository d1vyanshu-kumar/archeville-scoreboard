package com.archeville.scoreboard.domain;

import com.archeville.scoreboard.scoring.ScoreCalculator;

import java.util.*;
import java.util.stream.Collectors;

/**
 * The central tournament state.
 *
 * <p>Holds teams, the ordered list of shots (facts), and the current round.
 * All score queries compute from the shot list — no running totals are stored.
 *
 * <p>This class is the "single source of truth" for the tournament.
 */
public final class Tournament {

    private final List<Team> teams;
    private final Map<String, Team> teamsByName;
    private final Map<String, Archer> archersByName;
    private final List<Shot> shots;

    private List<String> archerOrder; // ORDER line: maps position to archer name
    private int currentRound;
    private boolean finished;
    private String winnerTeamName;
    private boolean orderRequiredBeforeNextRound; // true after a substitution

    public Tournament(List<Team> teams) {
        validateRoster(teams);
        this.teams = Collections.unmodifiableList(new ArrayList<>(teams));
        this.teamsByName = new LinkedHashMap<>();
        this.archersByName = new LinkedHashMap<>();
        this.shots = new ArrayList<>();
        this.currentRound = 1;
        this.finished = false;
        this.winnerTeamName = null;
        this.orderRequiredBeforeNextRound = false;

        for (Team team : teams) {
            teamsByName.put(team.name(), team);
            archersByName.put(team.archer1().name(), team.archer1());
            archersByName.put(team.archer2().name(), team.archer2());
            archersByName.put(team.reserve().name(), team.reserve());
        }
    }

    /**
     * Validates roster identities before building lookup maps. Archer names are
     * protocol identifiers used by ORDER, CORRECTION, and SUBSTITUTE commands,
     * so they must be unique across the tournament.
     */
    private static void validateRoster(List<Team> teams) {
        if (teams == null || teams.isEmpty()) {
            throw new IllegalArgumentException("Tournament must contain at least one team");
        }

        Set<String> teamNames = new HashSet<>();
        Set<String> archerNames = new HashSet<>();
        for (Team team : teams) {
            if (team == null) {
                throw new IllegalArgumentException("Tournament contains a null team");
            }
            requireUniqueName(team.name(), "team", teamNames);
            validateArcher(team.archer1(), team.name(), archerNames);
            validateArcher(team.archer2(), team.name(), archerNames);
            validateArcher(team.reserve(), team.name(), archerNames);
        }
    }

    private static void validateArcher(Archer archer, String teamName,
                                       Set<String> archerNames) {
        if (archer == null) {
            throw new IllegalArgumentException("Team " + teamName + " contains a null archer");
        }
        if (!teamName.equals(archer.teamName())) {
            throw new IllegalArgumentException("Archer " + archer.name()
                    + " belongs to " + archer.teamName() + ", not " + teamName);
        }
        requireUniqueName(archer.name(), "archer", archerNames);
    }

    private static void requireUniqueName(String name, String kind, Set<String> names) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A " + kind + " name must not be blank");
        }
        if (!names.add(name)) {
            throw new IllegalArgumentException("Duplicate " + kind + " name: " + name);
        }
    }

    // --- Accessors ---

    public List<Team> teams() {
        return teams;
    }

    public Team teamByName(String name) {
        return teamsByName.get(name);
    }

    public Archer archerByName(String name) {
        return archersByName.get(name);
    }

    public int currentRound() {
        return currentRound;
    }

    public boolean isFinished() {
        return finished;
    }

    public String winnerTeamName() {
        return winnerTeamName;
    }

    public List<String> archerOrder() {
        return archerOrder == null ? List.of() : Collections.unmodifiableList(archerOrder);
    }

    public boolean isOrderRequired() {
        return orderRequiredBeforeNextRound;
    }

    public List<Shot> allShots() {
        return Collections.unmodifiableList(shots);
    }

    // --- Mutators ---

    public void setArcherOrder(List<String> order) {
        this.archerOrder = new ArrayList<>(order);
        this.orderRequiredBeforeNextRound = false;
    }

    public void requireNewOrder() {
        this.orderRequiredBeforeNextRound = true;
    }

    public void addShots(List<Shot> roundShots) {
        this.shots.addAll(roundShots);
    }

    public void advanceRound() {
        this.currentRound++;
    }

    public void finish(String winnerName) {
        this.finished = true;
        this.winnerTeamName = winnerName;
    }

    // --- Score computation (from facts) ---

    /**
     * Computes the total individual score for an archer across all rounds.
     */
    public int individualScore(String archerName) {
        return shots.stream()
                .filter(s -> s.archerName().equals(archerName))
                .mapToInt(s -> ScoreCalculator.points(s.round(), s.circle()))
                .sum();
    }

    /**
     * Computes the total bonus points for a team across all rounds.
     */
    public int teamBonus(String teamName) {
        // Group shots by round, then check same-circle bonus for each round
        Map<Integer, List<Shot>> shotsByRound = shots.stream()
                .filter(s -> s.teamName().equals(teamName))
                .collect(Collectors.groupingBy(Shot::round));

        int totalBonus = 0;
        for (List<Shot> roundShots : shotsByRound.values()) {
            if (roundShots.size() == 2) {
                totalBonus += ScoreCalculator.bonus(
                        roundShots.get(0).circle(),
                        roundShots.get(1).circle());
            }
        }
        return totalBonus;
    }

    /**
     * Computes the total team score: sum of all archers' individual points + bonuses.
     */
    public int teamScore(String teamName) {
        int arrowPoints = shots.stream()
                .filter(s -> s.teamName().equals(teamName))
                .mapToInt(s -> ScoreCalculator.points(s.round(), s.circle()))
                .sum();
        return arrowPoints + teamBonus(teamName);
    }

    /**
     * Returns all shots for a specific team, ordered by round.
     * Used by EXPLAIN.
     */
    public List<Shot> shotsForTeam(String teamName) {
        return shots.stream()
                .filter(s -> s.teamName().equals(teamName))
                .toList();
    }

    /**
     * Returns the shots for a specific archer in a specific round.
     */
    public Shot findShot(String archerName, int round) {
        return shots.stream()
                .filter(s -> s.archerName().equals(archerName) && s.round() == round)
                .findFirst()
                .orElse(null);
    }

    /**
     * Returns the two shots for a team in a specific round.
     */
    public List<Shot> teamShotsInRound(String teamName, int round) {
        return shots.stream()
                .filter(s -> s.teamName().equals(teamName) && s.round() == round)
                .toList();
    }

    /**
     * Builds the display order of all archers (for individual scores) in team
     * roster order. Injured archers remain visible and reserves appear only
     * after activation.
     */
    public List<String> displayOrder() {
        List<String> display = new ArrayList<>();
        for (Team team : teams) {
            for (Archer participant : team.allParticipants()) {
                if (!display.contains(participant.name())) {
                    display.add(participant.name());
                }
            }
        }
        return display;
    }
}
