package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.workout.domain.Workout;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WorkoutRepository extends CrudRepository<Workout, Long> {

    /**
     * Finds a workout by its ID and owner. Returns empty if not found or if the
     * workout belongs to a different user.
     */
    @Query("""
            SELECT * FROM workout
            WHERE id = :workoutId AND telegram_user_id = :telegramUserId
            """)
    Optional<Workout> findByIdAndTelegramUserId(@Param("workoutId") long workoutId,
                                                 @Param("telegramUserId") long telegramUserId);

    /**
     * Returns recent workouts for a specific owner, ordered newest first.
     * Uses SQL LIMIT to avoid loading the entire table.
     */
    @Query("""
            SELECT * FROM workout
            WHERE telegram_user_id = :telegramUserId
            ORDER BY performed_at DESC, id DESC
            LIMIT :limit
            """)
    List<Workout> findByTelegramUserIdOrderByPerformedAtDescIdDesc(@Param("telegramUserId") long telegramUserId,
                                                                    @Param("limit") int limit);
}
