package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.comparison.ExerciseWithPerformedAt;
import com.example.gymtracker.workout.domain.Exercise;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ExerciseRepository extends CrudRepository<Exercise, Long> {

    /**
     * Finds exercises belonging to a specific workout AND owner.
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE w.id = :workoutId AND w.telegram_user_id = :telegramUserId
            ORDER BY we.position ASC
            """)
    List<Exercise> findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(@Param("workoutId") long workoutId,
                                                                       @Param("telegramUserId") long telegramUserId);

    /**
     * Finds exercises belonging to a specific workout AND owner (no ordering guarantee).
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE w.id = :workoutId AND w.telegram_user_id = :telegramUserId
            """)
    List<Exercise> findByWorkoutIdAndTelegramUserId(@Param("workoutId") long workoutId,
                                                     @Param("telegramUserId") long telegramUserId);

    /**
     * Finds the most recent occurrence of the exercise (case-insensitive) for the same owner,
     * chronologically before the given workout. "Most recent" means the previous execution
     * of the same exercise — filtered by owner and ordered by performed_at DESC, workout id DESC.
     *
     * <p>For workouts on the same date, the one with the smaller ID is considered earlier
     * (tie-breaker ensures correct ordering when backdating).
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) = LOWER(TRIM(:name))
              AND w.telegram_user_id = :telegramUserId
              AND we.workout_id <> :workoutId
              AND (
                  w.performed_at < :currentPerformedAt
                  OR (
                      w.performed_at = :currentPerformedAt
                      AND w.id < :currentWorkoutId
                  )
              )
            ORDER BY w.performed_at DESC, w.id DESC
            LIMIT 1
            """)
    Optional<Exercise> findPreviousByName(@Param("name") String name,
                                          @Param("workoutId") long workoutId,
                                          @Param("telegramUserId") long telegramUserId,
                                          @Param("currentPerformedAt") LocalDateTime currentPerformedAt,
                                          @Param("currentWorkoutId") long currentWorkoutId);

    /**
     * Finds the previous exercise occurrence and returns its workout's performed_at.
     */
    @Query("""
            SELECT w.performed_at FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) = LOWER(TRIM(:name))
              AND w.telegram_user_id = :telegramUserId
              AND we.workout_id <> :workoutId
              AND (
                  w.performed_at < :currentPerformedAt
                  OR (
                      w.performed_at = :currentPerformedAt
                      AND w.id < :currentWorkoutId
                  )
              )
            ORDER BY w.performed_at DESC, w.id DESC
            LIMIT 1
            """)
    Optional<LocalDateTime> findPreviousPerformedAt(@Param("name") String name,
                                                     @Param("workoutId") long workoutId,
                                                     @Param("telegramUserId") long telegramUserId,
                                                     @Param("currentPerformedAt") LocalDateTime currentPerformedAt,
                                                     @Param("currentWorkoutId") long currentWorkoutId);

    /**
     * Finds the most recent previous occurrence of an exercise and returns both
     * the exercise row and its workout's performed_at in a single query.
     */
    @Query("""
            SELECT we.id AS exercise_id, we.workout_id, we.name, we.position,
                   w.performed_at
            FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) = LOWER(TRIM(:name))
              AND w.telegram_user_id = :telegramUserId
              AND we.workout_id <> :workoutId
              AND (
                  w.performed_at < :currentPerformedAt
                  OR (
                      w.performed_at = :currentPerformedAt
                      AND w.id < :currentWorkoutId
                  )
              )
            ORDER BY w.performed_at DESC, w.id DESC
            LIMIT 1
            """)
    Optional<ExerciseWithPerformedAt> findPreviousWithPerformedAt(
            @Param("name") String name,
            @Param("workoutId") long workoutId,
            @Param("telegramUserId") long telegramUserId,
            @Param("currentPerformedAt") LocalDateTime currentPerformedAt,
            @Param("currentWorkoutId") long currentWorkoutId);

    /**
     * All occurrences of an exercise whose name contains the given pattern
     * (case-insensitive), for a specific owner, newest first. Used by the
     * {@code /exercise <name>} command.
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) LIKE '%' || LOWER(TRIM(:pattern)) || '%'
              AND w.telegram_user_id = :telegramUserId
            ORDER BY w.performed_at DESC, w.id DESC
            """)
    List<Exercise> findByNameContainingIgnoreCaseAndTelegramUserId(@Param("pattern") String pattern,
                                                                    @Param("telegramUserId") long telegramUserId);
}
