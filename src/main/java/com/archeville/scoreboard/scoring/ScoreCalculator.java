package com.archeville.scoreboard.scoring;

import com.archeville.scoreboard.domain.Circle;

/**
 * Calculates arrow points and team bonuses according to the tournament rules.
 *
 * <p>Scoring formula for round {@code r} (1-indexed):
 * <ul>
 *   <li>A = r + 4</li>
 *   <li>B = r + 3</li>
 *   <li>C = r + 2</li>
 *   <li>D = r + 1</li>
 *   <li>E = r</li>
 *   <li>F = 0 (miss)</li>
 * </ul>
 *
 * <p>Team bonus: +2 when both active archers hit the same scoring circle
 * in the same round. Two misses (F + F) do NOT earn a bonus.
 */
public final class ScoreCalculator {

    /** Points awarded when both archers hit the same scoring circle. */
    public static final int BONUS_POINTS = 2;

    /** Base score for circle A in round 1. */
    private static final int ROUND_1_TOP_SCORE = 5;

    private ScoreCalculator() {
        // Utility class — not instantiable
    }

    /**
     * Calculates the points for an arrow hitting a given circle in a given round.
     *
     * @param round the round number (1-indexed, must be >= 1)
     * @param circle the circle hit
     * @return the points scored, or 0 for a miss (F)
     * @throws IllegalArgumentException if round is less than 1
     */
    public static int points(int round, Circle circle) {
        if (round < 1) {
            throw new IllegalArgumentException("Round must be >= 1, got " + round);
        }
        if (!circle.isScoring()) {
            return 0;
        }
        // A(ordinal 0) = round + 4, B(ordinal 1) = round + 3, etc.
        return ROUND_1_TOP_SCORE + (round - 1) - circle.ordinal();
    }

    /**
     * Determines whether a same-circle bonus applies.
     *
     * <p>Both archers must have hit the same circle AND that circle must be
     * a scoring circle (not F). Two misses do not earn a bonus.
     *
     * @param circle1 circle hit by the first archer
     * @param circle2 circle hit by the second archer
     * @return the bonus points (2 or 0)
     */
    public static int bonus(Circle circle1, Circle circle2) {
        if (circle1 == circle2 && circle1.isScoring()) {
            return BONUS_POINTS;
        }
        return 0;
    }
}
