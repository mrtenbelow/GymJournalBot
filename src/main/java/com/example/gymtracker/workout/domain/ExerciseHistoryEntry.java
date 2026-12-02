package com.example.gymtracker.workout.domain;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One occurrence of an exercise in history, newest first.
 */
public record ExerciseHistoryEntry(LocalDateTime performedAt, List<WorkoutSet> sets) {
}
