package com.example.gymtracker.comparison;

import java.time.LocalDateTime;

/**
 * Projection of the most recent earlier occurrence of an exercise.
 *
 * @param exerciseId  the {@code workout_exercise.id} of the previous occurrence
 * @param performedAt the workout date/time of that occurrence
 */
public record PreviousExerciseOccurrence(long exerciseId, LocalDateTime performedAt) {
}
