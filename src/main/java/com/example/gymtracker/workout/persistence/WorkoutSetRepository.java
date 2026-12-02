package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.workout.domain.WorkoutSet;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface WorkoutSetRepository extends CrudRepository<WorkoutSet, Long> {

    /**
     * Finds sets for an exercise that belongs to the given owner.
     * The JOIN ensures we never leak sets from another user's exercise.
     */
    @Query("""
            SELECT ws.* FROM workout_set ws
            JOIN workout_exercise we ON ws.exercise_id = we.id
            JOIN workout w ON we.workout_id = w.id
            WHERE ws.exercise_id = :exerciseId
              AND w.telegram_user_id = :telegramUserId
            ORDER BY ws.position ASC
            """)
    List<WorkoutSet> findByExerciseIdAndTelegramUserIdOrderByPositionAsc(@Param("exerciseId") long exerciseId,
                                                                          @Param("telegramUserId") long telegramUserId);
}
