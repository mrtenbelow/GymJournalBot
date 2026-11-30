package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.persistence.ExerciseRepository;
import com.example.gymtracker.workout.persistence.WorkoutRepository;
import com.example.gymtracker.workout.persistence.WorkoutSetRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Finds, for every exercise of a saved workout, its previous occurrence and builds
 * comparison data. Only reads data — it knows nothing about Telegram messages.
 */
@Service
public class WorkoutComparisonService {

    private final ExerciseRepository exerciseRepository;
    private final WorkoutSetRepository workoutSetRepository;
    private final WorkoutRepository workoutRepository;

    public WorkoutComparisonService(ExerciseRepository exerciseRepository,
                                    WorkoutSetRepository workoutSetRepository,
                                    WorkoutRepository workoutRepository) {
        this.exerciseRepository = exerciseRepository;
        this.workoutSetRepository = workoutSetRepository;
        this.workoutRepository = workoutRepository;
    }

    /**
     * Compares the given (already saved) workout with the previous occurrence of each
     * of its exercises. Comparison is against the previous execution of the same exercise,
     * not necessarily the previous calendar workout.
     */
    public ComparisonResult compare(WorkoutDetails current) {
        List<ExerciseComparison> comparisons = new ArrayList<>();
        for (WorkoutDetails.ExerciseDetails exerciseDetails : current.exercises()) {
            Optional<Exercise> previousExercise = exerciseRepository
                    .findPreviousByName(exerciseDetails.name(), current.workout().getId());

            LocalDateTime previousPerformedAt = null;
            List<WorkoutSet> previousSets = List.of();
            if (previousExercise.isPresent()) {
                Exercise previous = previousExercise.get();
                previousSets = workoutSetRepository.findByExerciseIdOrderByPositionAsc(previous.getId());
                if (!previousSets.isEmpty()) {
                    previousPerformedAt = workoutRepository.findById(previous.getWorkoutId())
                            .map(Workout::getPerformedAt)
                            .orElse(null);
                }
            }
            comparisons.add(new ExerciseComparison(exerciseDetails.name(), exerciseDetails.sets(),
                    previousPerformedAt, previousSets));
        }
        return new ComparisonResult(current, comparisons);
    }
}