package com.example.gymtracker.parser;

import java.util.List;

/**
 * One exercise block inside a parsed workout.
 *
 * @param name exercise name
 * @param sets the sets performed for this exercise, in input order
 */
public record ParsedExercise(String name, List<ParsedSet> sets) {
}