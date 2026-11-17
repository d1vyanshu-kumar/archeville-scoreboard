package com.archeville.scoreboard.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Represents a team in the tournament.
 *
 * <p>Each team has two initial archers and one reserve. At most one substitution
 * is allowed: the reserve replaces an injured active archer, and the injured
 * archer's historical scores remain.
 *
 * <p>The team does NOT store running score totals. Scores are computed from the
 * shared shot list by the scoring engine.
 */
public final class Team {

    private final String name;
    private final Archer archer1;
    private final Archer archer2;
    private final Archer reserve;

    private final List<Archer> activeArchers;
    private final List<Archer> allArchers; // includes injured + reserve after joining
    private boolean substitutionUsed;
    private Archer injuredArcher;  // set after substitution

    public Team(String name, Archer archer1, Archer archer2, Archer reserve) {
        this.name = name;
        this.archer1 = archer1;
        this.archer2 = archer2;
        this.reserve = reserve;
        this.activeArchers = new ArrayList<>(List.of(archer1, archer2));
        this.allArchers = new ArrayList<>(List.of(archer1, archer2));
        this.substitutionUsed = false;
        this.injuredArcher = null;
    }

    public String name() {
        return name;
    }

    public Archer archer1() {
        return archer1;
    }

    public Archer archer2() {
        return archer2;
    }

    public Archer reserve() {
        return reserve;
    }

    public List<Archer> activeArchers() {
        return Collections.unmodifiableList(activeArchers);
    }

    /**
     * Returns all archers who have ever been part of this team's roster
     * (initial archers + reserve if activated). Used for display: injured
     * archers still appear on the scoreboard.
     */
    public List<Archer> allParticipants() {
        return Collections.unmodifiableList(allArchers);
    }

    public boolean isSubstitutionUsed() {
        return substitutionUsed;
    }

    public Archer injuredArcher() {
        return injuredArcher;
    }

    /**
     * Checks whether the given archer name belongs to a currently active archer.
     */
    public boolean isActive(String archerName) {
        return activeArchers.stream().anyMatch(a -> a.name().equals(archerName));
    }

    /**
     * Checks whether the given archer name belongs to any archer registered
     * with this team (active, injured, or reserve).
     */
    public boolean hasArcher(String archerName) {
        return archer1.name().equals(archerName)
                || archer2.name().equals(archerName)
                || reserve.name().equals(archerName);
    }

    /**
     * Substitutes the injured archer with the reserve.
     *
     * @param injuredName the name of the archer being replaced
     * @return a result describing success or the reason for rejection
     */
    public SubstitutionResult substitute(String injuredName, String replacementName) {
        if (substitutionUsed) {
            return SubstitutionResult.rejected(
                    name + " has already used its substitution");
        }

        if (!reserve.name().equals(replacementName)) {
            return SubstitutionResult.rejected(
                    replacementName + " is not " + name + "'s reserve");
        }

        Archer injured = activeArchers.stream()
                .filter(a -> a.name().equals(injuredName))
                .findFirst()
                .orElse(null);

        if (injured == null) {
            return SubstitutionResult.rejected(
                    injuredName + " is not an active archer for " + name);
        }

        // Apply substitution
        int index = activeArchers.indexOf(injured);
        activeArchers.set(index, reserve);
        allArchers.add(reserve);
        this.injuredArcher = injured;
        this.substitutionUsed = true;

        return SubstitutionResult.success(injured, reserve);
    }

    @Override
    public String toString() {
        return name;
    }

    /**
     * Result of a substitution attempt.
     */
    public sealed interface SubstitutionResult {

        record Success(Archer injured, Archer replacement) implements SubstitutionResult {}
        record Rejected(String reason) implements SubstitutionResult {}

        static SubstitutionResult success(Archer injured, Archer replacement) {
            return new Success(injured, replacement);
        }

        static SubstitutionResult rejected(String reason) {
            return new Rejected(reason);
        }
    }
}
