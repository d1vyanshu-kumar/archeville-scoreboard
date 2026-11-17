package com.archeville.scoreboard.domain;

/**
 * An immutable record of one arrow shot during the tournament.
 *
 * <p>This is a "fact" in the event-sourcing sense: individual scores, team
 * scores, and bonuses are all computed from the list of shots. A correction
 * mutates {@code circle} and sets {@code originalCircle} to preserve the
 * audit trail.
 *
 * <p>We use a mutable class (not a record) because corrections need to update
 * the circle in place. The alternative — replacing shots in a list — adds
 * complexity without benefit for this application size.
 */
public final class Shot {

    private final int round;
    private final String archerName;
    private final String teamName;
    private Circle circle;
    private Circle originalCircle; // null if never corrected

    public Shot(int round, String archerName, String teamName, Circle circle) {
        this.round = round;
        this.archerName = archerName;
        this.teamName = teamName;
        this.circle = circle;
        this.originalCircle = null;
    }

    public int round() {
        return round;
    }

    public String archerName() {
        return archerName;
    }

    public String teamName() {
        return teamName;
    }

    public Circle circle() {
        return circle;
    }

    public Circle originalCircle() {
        return originalCircle;
    }

    public boolean wasCorrected() {
        return originalCircle != null;
    }

    /**
     * Applies a correction to this shot. The current circle becomes the
     * originalCircle (preserving audit history), and the new circle is set.
     *
     * <p>If the shot was already corrected once, originalCircle keeps the
     * very first value (the one actually shot), not the intermediate correction.
     *
     * @param newCircle the corrected circle
     */
    public void correct(Circle newCircle) {
        if (this.originalCircle == null) {
            this.originalCircle = this.circle;
        }
        // If corrected multiple times, originalCircle stays as the first original
        this.circle = newCircle;
    }

    @Override
    public String toString() {
        String base = "Shot{round=" + round + ", archer=" + archerName
                + ", circle=" + circle;
        if (wasCorrected()) {
            base += ", originalCircle=" + originalCircle;
        }
        return base + "}";
    }
}
