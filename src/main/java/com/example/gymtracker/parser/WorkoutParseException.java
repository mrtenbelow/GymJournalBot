package com.example.gymtracker.parser;

/**
 * Signals that a workout message is invalid and therefore must not be saved.
 *
 * <p>The message text is user-facing and contains the offending input line when available.
 */
public class WorkoutParseException extends RuntimeException {

    private final String rawLine;

    public WorkoutParseException(String message) {
        this(message, null);
    }

    public WorkoutParseException(String message, String rawLine) {
        super(message);
        this.rawLine = rawLine;
    }

    /**
     * The exact input line that could not be parsed, or {@code null} when the error is
     * not related to a specific line.
     */
    public String getRawLine() {
        return rawLine;
    }
}