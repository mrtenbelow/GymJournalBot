package com.example.gymtracker.comparison;

import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.persistence.ExerciseRepository;
import com.example.gymtracker.workout.persistence.WorkoutRepository;
import com.example.gymtracker.workout.persistence.WorkoutSetRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkoutComparisonServiceTest {

    private final ExerciseRepository exerciseRepository = mock(ExerciseRepository.class);
    private final WorkoutSetRepository workoutSetRepository = mock(WorkoutSetRepository.class);
    private final WorkoutRepository workoutRepository = mock(WorkoutRepository.class);
    private final WorkoutComparisonService service =
            new WorkoutComparisonService(exerciseRepository, workoutSetRepository, workoutRepository);

    private static final LocalDateTime CURRENT_DATE = LocalDateTime.of(2026, 9, 3, 9, 30);
    private static final LocalDateTime PREVIOUS_DATE = LocalDateTime.of(2026, 9, 1, 9, 30);

    @Test
    void previousOccurrenceOfExerciseIsFound() {
        WorkoutDetails current = workout(1, "Bench press", setWith(80, 10));
        Exercise previous = new Exercise(5L, 4L, "Bench press", 0);
        Workout previousWorkout = new Workout(4L, PREVIOUS_DATE, null, PREVIOUS_DATE, PREVIOUS_DATE);

        when(exerciseRepository.findPreviousByName("Bench press", 1L)).thenReturn(Optional.of(previous));
        when(workoutSetRepository.findByExerciseIdOrderByPositionAsc(5L)).thenReturn(setWith(75, 10));
        when(workoutRepository.findById(4L)).thenReturn(Optional.of(previousWorkout));

        ComparisonResult result = service.compare(current);

        ExerciseComparison comparison = result.comparisons().get(0);
        assertTrue(comparison.hasPrevious());
        assertEquals("Bench press", comparison.name());
        assertEquals(PREVIOUS_DATE, comparison.previousPerformedAt());
        assertEquals(1, comparison.previousSets().size());
        assertEquals(new BigDecimal("75"), comparison.previousSets().get(0).getWeight());
        assertEquals(BestSetTrend.IMPROVED, comparison.trend());
    }

    @Test
    void currentWorkoutIsExcludedFromPreviousSearch() {
        WorkoutDetails current = workout(7, "Bench press", setWith(80, 10));
        when(exerciseRepository.findPreviousByName("Bench press", 7L)).thenReturn(Optional.empty());

        service.compare(current);

        verify(exerciseRepository).findPreviousByName(eq("Bench press"), eq(7L));
    }
@Test
    void comparisonSearchesPerExerciseNotByCalendarWorkout() {
        // Workout 1 (01.09): Bench press + Squats
        // Workout 2 (02.09): Bench press only
        // Workout 3 (03.09): Squats only  -> previous Squats must come from workout 1
        WorkoutDetails current = workout(3, "Squats", setWith(110, 8));
        Exercise previousSquat = new Exercise(9L, 1L, "Squats", 0);
        Workout workout1 = new Workout(1L, PREVIOUS_DATE, null, PREVIOUS_DATE, PREVIOUS_DATE);

        when(exerciseRepository.findPreviousByName("Squats", 3L)).thenReturn(Optional.of(previousSquat));
        when(workoutSetRepository.findByExerciseIdOrderByPositionAsc(9L)).thenReturn(setWith(100, 8));
        when(workoutRepository.findById(1L)).thenReturn(Optional.of(workout1));

        ComparisonResult result = service.compare(current);

        assertEquals(1, result.comparisons().size());
        ExerciseComparison comparison = result.comparisons().get(0);
        assertTrue(comparison.hasPrevious());
        assertEquals(PREVIOUS_DATE, comparison.previousPerformedAt());
        assertEquals(new BigDecimal("100"), comparison.previousSets().get(0).getWeight());
    }

    @Test
    void noHistoryProducesFirstComparison() {
        WorkoutDetails current = workout(1, "Front squat", setWith(60, 10));
        when(exerciseRepository.findPreviousByName("Front squat", 1L)).thenReturn(Optional.empty());

        ComparisonResult result = service.compare(current);

        ExerciseComparison comparison = result.comparisons().get(0);
        assertFalse(comparison.hasPrevious());
        assertNull(comparison.previousPerformedAt());
        assertTrue(comparison.previousSets().isEmpty());
        assertEquals(BestSetTrend.FIRST, comparison.trend());
    }

    @Test
    void comparesEveryExerciseInTheWorkout() {
        WorkoutDetails current = workout(1,
                "Bench press", setWith(80, 10),
                "Pull-ups", bwSet(10));

        when(exerciseRepository.findPreviousByName(anyString(), anyLong())).thenReturn(Optional.empty());

        ComparisonResult result = service.compare(current);

        assertEquals(2, result.comparisons().size());
        assertEquals(List.of("Bench press", "Pull-ups"),
                result.comparisons().stream().map(ExerciseComparison::name).toList());
    }

    private WorkoutDetails workout(long id, Object... nameAndSets) {
        Workout workout = new Workout(id, CURRENT_DATE, null, CURRENT_DATE, CURRENT_DATE);
        List<WorkoutDetails.ExerciseDetails> exercises = new java.util.ArrayList<>();
        for (int i = 0; i < nameAndSets.length; i += 2) {
            @SuppressWarnings("unchecked")
            List<WorkoutSet> sets = (List<WorkoutSet>) nameAndSets[i + 1];
            exercises.add(new WorkoutDetails.ExerciseDetails((String) nameAndSets[i], sets));
        }
        return new WorkoutDetails(workout, exercises);
    }

    private List<WorkoutSet> setWith(int weight, int reps) {
        return List.of(new WorkoutSet(1L, 1L, 0, BigDecimal.valueOf(weight), false, reps));
    }

    private List<WorkoutSet> bwSet(int reps) {
        return List.of(new WorkoutSet(2L, 1L, 0, null, true, reps));
    }
}