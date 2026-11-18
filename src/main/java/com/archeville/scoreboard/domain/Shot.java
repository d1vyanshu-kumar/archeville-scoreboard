package com.archeville.scoreboard.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * A record of one arrow shot during the tournament.
 *
 * <p>This is a "fact" in the event-sourcing sense: individual scores, team
 * scores, and bonuses are all computed from the list of shots. A correction
 * updates {@code circle}; the complete sequence of recorded circles is kept
 * so the audit trail remains available even after multiple corrections.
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
    private final List<Circle> circleHistory;

    public Shot(int round, String archerName, String teamName, Circle circle) {
        this.round = round;
        this.archerName = archerName;
        this.teamName = teamName;
        this.circle = circle;
        this.circleHistory = new ArrayList<>(List.of(circle));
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
        return wasCorrected() ? circleHistory.getFirst() : null;
    }

    public boolean wasCorrected() {
        return circleHistory.size() > 1;
    }

    /**
     * Returns the original recorded circle followed by every accepted
     * correction, in chronological order.
     */
    public List<Circle> circleHistory() {
        return Collections.unmodifiableList(circleHistory);
    }

    /**
     * Applies a correction to this shot and records it in the audit history.
     *
     * @param newCircle the corrected circle
     */
    public void correct(Circle newCircle) {
        this.circle = newCircle;
        this.circleHistory.add(newCircle);
    }

    @Override
    public String toString() {
        String base = "Shot{round=" + round + ", archer=" + archerName
                + ", circle=" + circle;
        if (wasCorrected()) {
            base += ", circleHistory=" + circleHistory;
        }
        return base + "}";
    }
}
