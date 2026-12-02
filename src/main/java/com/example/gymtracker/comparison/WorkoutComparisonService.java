package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.persistence.ExerciseRepository;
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

    public WorkoutComparisonService(ExerciseRepository exerciseRepository,
                                    WorkoutSetRepository workoutSetRepository) {
        this.exerciseRepository = exerciseRepository;
        this.workoutSetRepository = workoutSetRepository;
    }

    /**
     * Compares the given (already saved) workout with the previous occurrence of each
     * of its exercises. Comparison is against the previous execution of the same exercise,
     * filtered by owner and ordered chronologically.
     */
    public ComparisonResult compare(long telegramUserId, WorkoutDetails current) {
        WorkoutDetails.ExerciseDetails[] exerciseDetailsArr = current.exercises().toArray(new WorkoutDetails.ExerciseDetails[0]);
        List<ExerciseComparison> comparisons = new ArrayList<>();
        
        for (WorkoutDetails.ExerciseDetails exerciseDetails : exerciseDetailsArr) {
            LocalDateTime currentPerformedAt = current.workout().getPerformedAt();
            long currentWorkoutId = current.workout().getId();
            
            // Get the previous performed_at first
            Optional<LocalDateTime> previousPerformedAtOpt = exerciseRepository.findPreviousPerformedAt(
                    exerciseDetails.name(),
                    currentWorkoutId,
                    telegramUserId,
                    currentPerformedAt,
                    currentWorkoutId);

            // Get the previous exercise for its sets
            Optional<Exercise> previousExercise = exerciseRepository.findPreviousByName(
                    exerciseDetails.name(),
                    currentWorkoutId,
                    telegramUserId,
                    currentPerformedAt,
                    currentWorkoutId);

            LocalDateTime previousPerformedAt = previousPerformedAtOpt.orElse(null);
            List<WorkoutSet> previousSets = List.of();
            if (previousExercise.isPresent()) {
                Exercise previous = previousExercise.get();
                previousSets = workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(
                        previous.getId(), telegramUserId);
            }
            
            comparisons.add(new ExerciseComparison(exerciseDetails.name(), exerciseDetails.sets(),
                    previousPerformedAt, previousSets));
        }
        return new ComparisonResult(current, comparisons);
    }
}
