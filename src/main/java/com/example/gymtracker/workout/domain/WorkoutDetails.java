package com.example.gymtracker.workout.domain;

import java.util.List;

/**
 * A complete workout aggregate returned to the upper layers: the workout row together with
 * its exercises and their sets, in input order.
 */
public record WorkoutDetails(Workout workout, List<ExerciseDetails> exercises) {

    /**
     * One exercise with its sets.
     */
    public record ExerciseDetails(String name, List<WorkoutSet> sets) {
    }
}