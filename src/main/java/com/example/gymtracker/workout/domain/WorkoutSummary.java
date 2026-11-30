package com.example.gymtracker.workout.domain;

import java.time.LocalDateTime;
import java.util.List;

/**
 * A short workout entry used in the recent-workouts list.
 */
public record WorkoutSummary(long id, LocalDateTime performedAt, List<String> exerciseNames) {
}