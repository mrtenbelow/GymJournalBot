package com.example.gymtracker.workout.application;

public class WorkoutNotFoundException extends RuntimeException {

    private final long workoutId;

    public WorkoutNotFoundException(long workoutId) {
        super("Workout " + workoutId + " does not exist");
        this.workoutId = workoutId;
    }

    public long getWorkoutId() {
        return workoutId;
    }
}