package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.Exercise;

import java.time.LocalDateTime;

/**
 * Exercise row paired with the workout's performed_at timestamp.
 * Used by {@code findPreviousWithPerformedAt} to return both pieces of data
 * in a single query without a separate round-trip.
 */
public record ExerciseWithPerformedAt(Exercise exercise, LocalDateTime performedAt) {
}
