package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.workout.domain.Exercise;
import org.springframework.data.jdbc.repository.query.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ExerciseRepository extends CrudRepository<Exercise, Long> {

    List<Exercise> findByWorkoutIdOrderByPositionAsc(Long workoutId);

    List<Exercise> findByWorkoutId(Long workoutId);

    /**
     * Finds the most recent occurrence of the exercise (case-insensitive) in any workout
     * other than the given one. "Most recent" is determined by the workout date, not by the
     * insertion order — comparison is against the previous execution of the same exercise.
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) = LOWER(TRIM(:name))
              AND we.workout_id <> :workoutId
            ORDER BY w.performed_at DESC, w.id DESC
            LIMIT 1
            """)
    Optional<Exercise> findPreviousByName(@Param("name") String name, @Param("workoutId") Long workoutId);

    /**
     * All occurrences of an exercise whose name contains the given pattern
     * (case-insensitive), newest first. Used by the {@code /exercise <name>} command.
     */
    @Query("""
            SELECT we.* FROM workout_exercise we
            JOIN workout w ON we.workout_id = w.id
            WHERE LOWER(TRIM(we.name)) LIKE '%' || LOWER(TRIM(:pattern)) || '%'
            ORDER BY w.performed_at DESC, w.id DESC
            """)
    List<Exercise> findByNameContainingIgnoreCase(@Param("pattern") String pattern);
}