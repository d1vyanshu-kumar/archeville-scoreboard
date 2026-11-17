package com.archeville.scoreboard.input;

import java.util.List;

/**
 * Represents a parsed tournament command.
 *
 * <p>Each variant models one distinct command type the scoreboard engine
 * can process. Using a sealed interface with records enables exhaustive
 * pattern matching in Java 21 switch expressions — the compiler guarantees
 * every command type is handled.
 */
public sealed interface Command {

    /** Sets the order in which round results map to archers. */
    record Order(List<String> archerNames) implements Command {}

    /** A round of results — one circle value per archer, in ORDER sequence. */
    record Round(List<String> values) implements Command {}

    /** Corrects an archer's shot in the most recently completed round. */
    record Correction(String archerName, String newCircle) implements Command {}

    /** Replaces an injured archer with the team's reserve. */
    record Substitution(String injured, String replacement) implements Command {}

    /** Requests a detailed score explanation for a team. */
    record Explain(String teamName) implements Command {}

    /** A blank or empty line — silently skipped. */
    record Blank() implements Command {}
}
