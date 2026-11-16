package com.archeville.scoreboard.domain;

/**
 * Represents the five scoring circles on the archery board (A through E)
 * and F for a miss.
 *
 * <p>Ordinal values are used in score calculation:
 * A=0 (center, highest), B=1, C=2, D=3, E=4 (outermost).
 * F represents a miss and always scores 0.
 */
public enum Circle {
    A, B, C, D, E, F;

    /**
     * Parses a single character into a Circle.
     *
     * @param value the character to parse (case-sensitive, must be uppercase)
     * @return the matching Circle
     * @throws IllegalArgumentException if the character is not a valid circle
     */
    public static Circle parse(String value) {
        String trimmed = value.trim();
        if (trimmed.length() != 1) {
            throw new IllegalArgumentException("\"" + value + "\" is not a valid circle");
        }
        char ch = trimmed.charAt(0);
        return switch (ch) {
            case 'A' -> A;
            case 'B' -> B;
            case 'C' -> C;
            case 'D' -> D;
            case 'E' -> E;
            case 'F' -> F;
            default -> throw new IllegalArgumentException(ch + " is not a circle");
        };
    }

    /**
     * @return true if this circle is a scoring circle (not a miss)
     */
    public boolean isScoring() {
        return this != F;
    }
}
