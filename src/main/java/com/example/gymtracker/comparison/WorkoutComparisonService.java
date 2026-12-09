package com.example.gymtracker.comparison;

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
        List<ExerciseComparison> comparisons = new ArrayList<>();

        for (WorkoutDetails.ExerciseDetails exerciseDetails : current.exercises()) {
            long currentWorkoutId = current.workout().getId();
            LocalDateTime currentPerformedAt = current.workout().getPerformedAt();

            Optional<PreviousExerciseOccurrence> previous = exerciseRepository.findPreviousOccurrence(
                    exerciseDetails.name(),
                    currentWorkoutId,
                    telegramUserId,
                    currentPerformedAt,
                    currentWorkoutId);

            LocalDateTime previousPerformedAt = null;
            List<WorkoutSet> previousSets = List.of();
            if (previous.isPresent()) {
                PreviousExerciseOccurrence entry = previous.get();
                previousPerformedAt = entry.performedAt();
                previousSets = workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(
                        entry.exerciseId(), telegramUserId);
            }

            comparisons.add(new ExerciseComparison(exerciseDetails.name(), exerciseDetails.sets(),
                    previousPerformedAt, previousSets));
        }
        return new ComparisonResult(current, comparisons);
    }
}
