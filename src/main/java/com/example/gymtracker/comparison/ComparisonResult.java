package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.WorkoutDetails;

import java.util.List;

/**
 * Comparison of an entire saved workout: one {@link ExerciseComparison} per exercise.
 */
public record ComparisonResult(WorkoutDetails workout, List<ExerciseComparison> comparisons) {
}