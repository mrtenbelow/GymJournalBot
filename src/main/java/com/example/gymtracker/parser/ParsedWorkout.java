package com.example.gymtracker.parser;

import java.time.LocalDate;
import java.util.List;

/**
 * A workout parsed from a raw text message.
 *
 * @param workoutDate the explicit workout date from the message, or {@code null} when not specified
 * @param comment     optional workout comment (from {@code #} lines), or {@code null}
 * @param exercises   exercises in input order
 */
public record ParsedWorkout(LocalDate workoutDate, String comment, List<ParsedExercise> exercises) {
}
