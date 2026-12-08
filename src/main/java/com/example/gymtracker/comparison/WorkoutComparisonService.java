package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.persistence.WorkoutSetRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Finds, for every exercise of a saved workout, its previous occurrence and builds
 * comparison data. Only reads data — it knows nothing about Telegram messages.
 */
@Service
public class WorkoutComparisonService {

    private final JdbcTemplate jdbcTemplate;
    private final WorkoutSetRepository workoutSetRepository;

    public WorkoutComparisonService(JdbcTemplate jdbcTemplate,
                                    WorkoutSetRepository workoutSetRepository) {
        this.jdbcTemplate = jdbcTemplate;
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
            long currentWorkoutId = current.workout().getId();
            LocalDateTime currentPerformedAt = current.workout().getPerformedAt();

            Optional<PreviousExercise> previous = findPreviousExercise(
                    exerciseDetails.name(),
                    currentWorkoutId,
                    telegramUserId,
                    currentPerformedAt,
                    currentWorkoutId);

            LocalDateTime previousPerformedAt = null;
            List<WorkoutSet> previousSets = List.of();
            if (previous.isPresent()) {
                PreviousExercise entry = previous.get();
                previousPerformedAt = entry.performedAt();
                previousSets = workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(
                        entry.exerciseId(), telegramUserId);
            }
            
            comparisons.add(new ExerciseComparison(exerciseDetails.name(), exerciseDetails.sets(),
                    previousPerformedAt, previousSets));
        }
        return new ComparisonResult(current, comparisons);
    }

    private record PreviousExercise(long exerciseId, LocalDateTime performedAt) {}

    private Optional<PreviousExercise> findPreviousExercise(String name, long workoutId,
                                                            long telegramUserId,
                                                            LocalDateTime currentPerformedAt,
                                                            long currentWorkoutId) {
        String sql = """
                SELECT we.id AS exercise_id, w.performed_at
                FROM workout_exercise we
                JOIN workout w ON we.workout_id = w.id
                WHERE LOWER(TRIM(we.name)) = LOWER(TRIM(?))
                  AND w.telegram_user_id = ?
                  AND we.workout_id <> ?
                  AND (
                      w.performed_at < ?
                      OR (
                          w.performed_at = ?
                          AND w.id < ?
                      )
                  )
                ORDER BY w.performed_at DESC, w.id DESC
                LIMIT 1
                """;
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, name, telegramUserId,
                workoutId, currentPerformedAt, currentPerformedAt, currentWorkoutId);
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Map<String, Object> row = rows.get(0);
        return Optional.of(new PreviousExercise(
                ((Number) row.get("exercise_id")).longValue(),
                (LocalDateTime) row.get("performed_at")));
    }
}
