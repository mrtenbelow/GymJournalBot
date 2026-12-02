package com.example.gymtracker.workout.application;

import com.example.gymtracker.parser.ParsedExercise;
import com.example.gymtracker.parser.ParsedSet;
import com.example.gymtracker.parser.ParsedWorkout;
import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.ExerciseHistoryEntry;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSet;
import com.example.gymtracker.workout.domain.WorkoutSummary;
import com.example.gymtracker.workout.persistence.ExerciseRepository;
import com.example.gymtracker.workout.persistence.WorkoutRepository;
import com.example.gymtracker.workout.persistence.WorkoutSetRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WorkoutServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 3, 12, 0);
    private static final LocalDateTime PREVIOUS_DATE = LocalDateTime.of(2026, 9, 1, 12, 0);
    private static final long TELEGRAM_USER_ID = 12345L;

    private WorkoutRepository workoutRepository;
    private ExerciseRepository exerciseRepository;
    private WorkoutSetRepository workoutSetRepository;
    private WorkoutService service;

    private final Map<Long, List<WorkoutSet>> setsByExercise = new HashMap<>();
    private final Map<Long, Exercise> savedExercises = new HashMap<>();

    @BeforeEach
    void setUp() {
        workoutRepository = mock(WorkoutRepository.class);
        exerciseRepository = mock(ExerciseRepository.class);
        workoutSetRepository = mock(WorkoutSetRepository.class);
        service = new WorkoutService(workoutRepository, exerciseRepository, workoutSetRepository,
                Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));

        setsByExercise.clear();
        savedExercises.clear();

        when(workoutSetRepository.save(any(WorkoutSet.class))).thenAnswer(invocation -> {
            WorkoutSet set = invocation.getArgument(0);
            setsByExercise.computeIfAbsent(set.getExerciseId(), k -> new ArrayList<>()).add(set);
            if (set.getId() == null) {
                set.setId((long) (set.getPosition() + 1));
            }
            return set;
        });
        when(workoutSetRepository.findByExerciseIdAndTelegramUserIdOrderByPositionAsc(anyLong(), anyLong())).thenAnswer(invocation ->
                List.copyOf(setsByExercise.getOrDefault(invocation.getArgument(0), List.of())));

        when(exerciseRepository.save(any(Exercise.class))).thenAnswer(invocation -> {
            Exercise exercise = invocation.getArgument(0);
            if (exercise.getId() == null) {
                exercise.setId(100L + exercise.getPosition());
            }
            savedExercises.put(exercise.getId(), exercise);
            return exercise;
        });
    }

    @Test
    void createPersistsWorkoutWithExercisesAndSetsAndReturnsDetails() {
        ParsedWorkout parsed = new ParsedWorkout(null, "Leg day",
                List.of(new ParsedExercise("Bench press",
                                List.of(new ParsedSet(new BigDecimal("80"), false, 10),
                                        new ParsedSet(new BigDecimal("80"), false, 8))),
                        new ParsedExercise("Pull-ups",
                                List.of(new ParsedSet(null, true, 10)))));

        Workout savedWorkout = new Workout(10L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 9, 3, 12, 0), "Leg day", NOW, NOW);
        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> {
            Workout workout = invocation.getArgument(0);
            workout.setId(10L);
            return workout;
        });
        when(workoutRepository.findByIdAndTelegramUserId(10L, TELEGRAM_USER_ID)).thenReturn(Optional.of(savedWorkout));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(10L, TELEGRAM_USER_ID)).thenReturn(
                List.of(new Exercise(100L, 10L, "Bench press", 0),
                        new Exercise(101L, 10L, "Pull-ups", 1)));

        WorkoutDetails details = service.create(TELEGRAM_USER_ID, parsed, null);

        assertEquals(10L, details.workout().getId());
        assertEquals(LocalDateTime.of(2026, 9, 3, 12, 0), details.workout().getPerformedAt());
        assertEquals(2, details.exercises().size());
        assertEquals("Bench press", details.exercises().get(0).name());
        assertEquals(2, details.exercises().get(0).sets().size());
        assertEquals("Pull-ups", details.exercises().get(1).name());
        assertTrue(details.exercises().get(1).sets().get(0).isBodyweight());

        verify(workoutRepository).save(any(Workout.class));
    }

    @Test
    void createWithExplicitDate() {
        ParsedWorkout parsed = new ParsedWorkout(null, null,
                List.of(new ParsedExercise("Bench press",
                        List.of(new ParsedSet(new BigDecimal("80"), false, 10)))));

        Workout savedWorkout = new Workout(10L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 11, 25, 0, 0), null, NOW, NOW);
        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> {
            Workout workout = invocation.getArgument(0);
            workout.setId(10L);
            return workout;
        });
        when(workoutRepository.findByIdAndTelegramUserId(10L, TELEGRAM_USER_ID)).thenReturn(Optional.of(savedWorkout));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(10L, TELEGRAM_USER_ID)).thenReturn(
                List.of(new Exercise(100L, 10L, "Bench press", 0)));

        WorkoutDetails details = service.create(TELEGRAM_USER_ID, parsed, LocalDate.of(2026, 11, 25));

        assertEquals(LocalDate.of(2026, 11, 25), details.workout().getPerformedAt().toLocalDate());
    }

    @Test
    void findByIdReturnsEmptyForMissingWorkout() {
        when(workoutRepository.findByIdAndTelegramUserId(123L, TELEGRAM_USER_ID)).thenReturn(Optional.empty());
        assertTrue(service.findById(TELEGRAM_USER_ID, 123L).isEmpty());
    }

    @Test
    void updateReplacesExercisesAndSetsButPreservesOriginalDate() {
        ParsedWorkout parsed = new ParsedWorkout(null, "New comment",
                List.of(new ParsedExercise("Incline press",
                        List.of(new ParsedSet(new BigDecimal("60"), false, 8)))));

        Workout existing = new Workout(5L, TELEGRAM_USER_ID, PREVIOUS_DATE, "Old comment", NOW.minusDays(2), NOW.minusDays(2));
        when(workoutRepository.findByIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(Optional.of(existing));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(
                List.of(new Exercise(50L, 5L, "Bench press", 0)));
        setsByExercise.put(50L, new ArrayList<>(List.of(new WorkoutSet(1L, 50L, 0, new BigDecimal("80"), false, 10))));

        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(workoutRepository.findByIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(Optional.of(existing));
        when(exerciseRepository.save(any(Exercise.class))).thenAnswer(invocation -> {
            Exercise exercise = invocation.getArgument(0);
            if (exercise.getId() == null) {
                exercise.setId(200L + exercise.getPosition());
            }
            return exercise;
        });
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(5L, TELEGRAM_USER_ID))
                .thenReturn(List.of(new Exercise(200L, 5L, "Incline press", 0)));

        WorkoutDetails updated = service.update(TELEGRAM_USER_ID, 5L, parsed);

        ArgumentCaptor<Workout> workoutCaptor = ArgumentCaptor.forClass(Workout.class);
        verify(workoutRepository).save(workoutCaptor.capture());
        Workout saved = workoutCaptor.getValue();

        assertEquals(5L, saved.getId());
        assertEquals(PREVIOUS_DATE, saved.getPerformedAt(), "original date must be preserved");
        assertEquals("New comment", saved.getComment());
        assertEquals(NOW, saved.getUpdatedAt());

        WorkoutSet oldSet = setsByExercise.get(50L).stream()
                .filter(set -> set.getExerciseId() == 50L).findFirst().orElseThrow();
        verify(workoutSetRepository).deleteAll(List.of(oldSet));
        verify(exerciseRepository).deleteById(50L);

        assertEquals("Incline press", updated.exercises().get(0).name());
        assertEquals(new BigDecimal("60"), updated.exercises().get(0).sets().get(0).getWeight());
    }

    @Test
    void updateWithDateChangesDate() {
        ParsedWorkout parsed = new ParsedWorkout(LocalDate.of(2026, 11, 25), "New comment",
                List.of(new ParsedExercise("Bench press",
                        List.of(new ParsedSet(new BigDecimal("80"), false, 10)))));

        Workout existing = new Workout(5L, TELEGRAM_USER_ID, PREVIOUS_DATE, "Old comment", NOW.minusDays(2), NOW.minusDays(2));
        when(workoutRepository.findByIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(Optional.of(existing));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(
                List.of(new Exercise(50L, 5L, "Bench press", 0)));
        setsByExercise.put(50L, new ArrayList<>(List.of(new WorkoutSet(1L, 50L, 0, new BigDecimal("80"), false, 10))));

        when(workoutRepository.save(any(Workout.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(workoutRepository.findByIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(Optional.of(existing));
        when(exerciseRepository.save(any(Exercise.class))).thenAnswer(invocation -> {
            Exercise exercise = invocation.getArgument(0);
            if (exercise.getId() == null) {
                exercise.setId(200L + exercise.getPosition());
            }
            return exercise;
        });
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(5L, TELEGRAM_USER_ID))
                .thenReturn(List.of(new Exercise(200L, 5L, "Bench press", 0)));

        WorkoutDetails updated = service.update(TELEGRAM_USER_ID, 5L, parsed);

        assertEquals(LocalDate.of(2026, 11, 25), updated.workout().getPerformedAt().toLocalDate());
    }

    @Test
    void updateThrowsWhenWorkoutIsMissing() {
        when(workoutRepository.findByIdAndTelegramUserId(999L, TELEGRAM_USER_ID)).thenReturn(Optional.empty());
        ParsedWorkout parsed = new ParsedWorkout(null, null,
                List.of(new ParsedExercise("Bench press", List.of(new ParsedSet(new BigDecimal("80"), false, 10)))));

        org.junit.jupiter.api.Assertions.assertThrows(WorkoutNotFoundException.class,
                () -> service.update(TELEGRAM_USER_ID, 999L, parsed));
    }

    @Test
    void deleteRemovesSetsExercisesAndWorkout() {
        when(workoutRepository.findByIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(Optional.of(
                new Workout(5L, TELEGRAM_USER_ID, PREVIOUS_DATE, null, NOW, NOW)));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserId(5L, TELEGRAM_USER_ID)).thenReturn(
                List.of(new Exercise(50L, 5L, "Bench press", 0)));
        setsByExercise.put(50L, new ArrayList<>(List.of(new WorkoutSet(1L, 50L, 0, new BigDecimal("80"), false, 10))));

        service.delete(TELEGRAM_USER_ID, 5L);

        verify(workoutSetRepository).deleteAll(any());
        verify(exerciseRepository).deleteById(50L);
        verify(workoutRepository).deleteById(5L);
    }

    @Test
    void listRecentReturnsNewestFirstAndHonoursLimit() {
        Workout w1 = new Workout(1L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 9, 3, 9, 0), null, NOW, NOW);
        Workout w2 = new Workout(2L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 9, 1, 9, 0), null, NOW, NOW);
        Workout w3 = new Workout(3L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 8, 30, 9, 0), null, NOW, NOW);
        when(workoutRepository.findByTelegramUserIdOrderByPerformedAtDescIdDesc(TELEGRAM_USER_ID, 2))
                .thenReturn(List.of(w1, w2));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(1L, TELEGRAM_USER_ID))
                .thenReturn(List.of(new Exercise(1L, 1L, "Bench press", 0)));
        when(exerciseRepository.findByWorkoutIdAndTelegramUserIdOrderByPositionAsc(2L, TELEGRAM_USER_ID))
                .thenReturn(List.of(new Exercise(1L, 2L, "Squats", 0)));

        List<WorkoutSummary> recent = service.listRecent(TELEGRAM_USER_ID, 2);

        assertEquals(2, recent.size());
        assertEquals(1L, recent.get(0).id());
        assertEquals(2L, recent.get(1).id());
        assertEquals(List.of("Bench press"), recent.get(0).exerciseNames());
    }

    @Test
    void exerciseHistoryReturnsDatesAndSets() {
        when(exerciseRepository.findByNameContainingIgnoreCaseAndTelegramUserId("bench", TELEGRAM_USER_ID))
                .thenReturn(List.of(
                        new Exercise(5L, 4L, "Bench press", 0),
                        new Exercise(8L, 7L, "Bench press", 0)));
        when(workoutRepository.findByIdAndTelegramUserId(4L, TELEGRAM_USER_ID)).thenReturn(Optional.of(
                new Workout(4L, TELEGRAM_USER_ID, PREVIOUS_DATE, null, NOW, NOW)));
        when(workoutRepository.findByIdAndTelegramUserId(7L, TELEGRAM_USER_ID)).thenReturn(Optional.of(
                new Workout(7L, TELEGRAM_USER_ID, LocalDateTime.of(2026, 9, 3, 9, 0), null, NOW, NOW)));
        setsByExercise.put(5L, new ArrayList<>(List.of(new WorkoutSet(1L, 5L, 0, new BigDecimal("75"), false, 10))));
        setsByExercise.put(8L, new ArrayList<>(List.of(new WorkoutSet(2L, 8L, 0, new BigDecimal("80"), false, 10))));

        List<ExerciseHistoryEntry> history = service.exerciseHistory(TELEGRAM_USER_ID, "bench");

        assertEquals(2, history.size());
        assertEquals(LocalDateTime.of(2026, 9, 3, 9, 0), history.get(0).performedAt());
        assertEquals(PREVIOUS_DATE, history.get(1).performedAt());
        assertEquals(new BigDecimal("80"), history.get(0).sets().get(0).getWeight());
        assertEquals(new BigDecimal("75"), history.get(1).sets().get(0).getWeight());
    }
}
