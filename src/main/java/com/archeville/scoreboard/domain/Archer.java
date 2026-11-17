package com.archeville.scoreboard.domain;

/**
 * Represents an archer in the tournament.
 *
 * <p>An archer belongs to exactly one team. Their individual score is computed
 * from the shot records, not stored here. This class is primarily an identity
 * object used for registration, ordering, and display.
 */
public final class Archer {

    private final String name;
    private final String teamName;

    public Archer(String name, String teamName) {
        this.name = name;
        this.teamName = teamName;
    }

    public String name() {
        return name;
    }

    public String teamName() {
        return teamName;
    }

    @Override
    public String toString() {
        return name + " (" + teamName + ")";
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Archer other)) return false;
        return name.equals(other.name) && teamName.equals(other.teamName);
    }

    @Override
    public int hashCode() {
        return name.hashCode() * 31 + teamName.hashCode();
    }
}
