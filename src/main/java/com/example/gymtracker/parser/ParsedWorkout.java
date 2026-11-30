package com.example.gymtracker.parser;

import java.util.List;

/**
 * A workout parsed from a raw text message.
 *
 * @param comment   optional workout comment (from {@code #} lines), or {@code null}
 * @param exercises exercises in input order
 */
public record ParsedWorkout(String comment, List<ParsedExercise> exercises) {
}