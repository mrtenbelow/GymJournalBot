package com.example.gymtracker.workout.persistence;

import com.example.gymtracker.comparison.WorkoutComparisonService;
import com.example.gymtracker.parser.ParsedExercise;
import com.example.gymtracker.parser.ParsedSet;
import com.example.gymtracker.parser.ParsedWorkout;
import com.example.gymtracker.workout.application.WorkoutService;
import com.example.gymtracker.workout.domain.Exercise;
import com.example.gymtracker.workout.domain.Workout;
import com.example.gymtracker.workout.domain.WorkoutDetails;
import com.example.gymtracker.workout.domain.WorkoutSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs against a real SQLite database file created inside {@code target/}.
 * Schema + foreign keys + workout/exercise/set persistence are verified end to end.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/gym-it.db",
        "spring.sql.init.mode=always"
})
class WorkoutPersistenceIntegrationTest {

    @Autowired
    private WorkoutService workoutService;

    @Autowired
    private WorkoutComparisonService comparisonService;

    @Autowired
    private WorkoutRepository workoutRepository;

    @Autowired
    private ExerciseRepository exerciseRepository;

    @Autowired
    private WorkoutSetRepository workoutSetRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        jdbcTemplate.update("DELETE FROM workout_set");
        jdbcTemplate.update("DELETE FROM workout_exercise");
        jdbcTemplate.update("DELETE FROM workout");
    }

    @Test
    void schemaIsCreated() {
        Integer tables = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM sqlite_master
                WHERE type = 'table' AND name IN ('workout', 'workout_exercise', 'workout_set')
                """, Integer.class);
        assertEquals(3, tables);
    }

    @Test
    void workoutWithExercisesAndSetsIsPersistedAndReadBack() {
        WorkoutDetails saved = createWorkout(testWorkout());

        WorkoutDetails loaded = workoutService.findById(saved.workout().getId()).orElseThrow();

        assertEquals(LocalDateTime.of(2026, 9, 3, 9, 0), loaded.workout().getPerformedAt());
        assertEquals("Bench day", loaded.workout().getComment());
        assertEquals("Bench press", loaded.exercises().get(0).name());
        assertEquals(3, loaded.exercises().get(0).sets().size());
        assertEquals(new BigDecimal("80"), loaded.exercises().get(0).sets().get(0).getWeight());
        assertEquals(10, loaded.exercises().get(0).sets().get(0).getRepetitions());
        assertEquals("Pull-ups", loaded.exercises().get(1).name());
        assertTrue(loaded.exercises().get(1).sets().get(0).isBodyweight());

        // raw DB state
        assertEquals(1, count("workout"));
        assertEquals(2, count("workout_exercise"));
        assertEquals(4, count("workout_set"));
    }

    @Test
    void foreignKeysAreEnforced() {
        assertThrows(DataAccessException.class,
                () -> exerciseRepository.save(new Exercise(null, 999_999L, "Ghost", 0)));
    }

    @Test
    void deletingWorkoutCascadesToExercisesAndSets() {
        WorkoutDetails saved = createWorkout(testWorkout());
        long workoutId = saved.workout().getId();

        workoutRepository.deleteById(workoutId);

        assertEquals(0, count("workout"));
        assertEquals(0, count("workout_exercise"));
        assertEquals(0, count("workout_set"));
    }

    @Test
    void deleteViaServiceRemovesEverything() {
        WorkoutDetails saved = createWorkout(testWorkout());
        long workoutId = saved.workout().getId();

        workoutService.delete(workoutId);

        assertTrue(workoutService.findById(workoutId).isEmpty());
        assertEquals(0, count("workout_exercise"));
        assertEquals(0, count("workout_set"));
    }
@Test
    void updateReplacesContentAndPreservesOriginalDate() {
        WorkoutDetails saved = createWorkout(testWorkout());
        long workoutId = saved.workout().getId();
        LocalDateTime originalDate = saved.workout().getPerformedAt();

        ParsedWorkout corrected = new ParsedWorkout("Edited note",
                List.of(new ParsedExercise("Incline press",
                        List.of(new ParsedSet(new BigDecimal("60"), false, 8)))));

        WorkoutDetails updated = workoutService.update(workoutId, corrected);

        assertEquals(workoutId, updated.workout().getId());
        assertEquals(originalDate, updated.workout().getPerformedAt(),
                "edit must preserve the original workout date");
        assertEquals("Edited note", updated.workout().getComment());
        assertEquals("Incline press", updated.exercises().get(0).name());
        assertEquals(1, updated.exercises().size());

        assertEquals(1, count("workout_exercise"));
        assertEquals(1, count("workout_set"));
    }

    @Test
    void listRecentOrdersNewestFirst() {
        createWorkoutAt("Bench press", "80 x 10", LocalDateTime.of(2026, 9, 1, 9, 0));
        createWorkoutAt("Bench press", "82.5 x 10", LocalDateTime.of(2026, 9, 3, 9, 0));

        List<WorkoutSummary> recent = workoutService.listRecent(10);

        assertEquals(2, recent.size());
        assertEquals(LocalDateTime.of(2026, 9, 3, 9, 0), recent.get(0).performedAt());
        assertEquals(LocalDateTime.of(2026, 9, 1, 9, 0), recent.get(1).performedAt());
        assertEquals(List.of("Bench press"), recent.get(0).exerciseNames());
    }

    @Test
    void exerciseHistoryReturnsAllOccurrencesNewestFirst() {
        createWorkoutAt("Bench press", "75 x 10", LocalDateTime.of(2026, 9, 1, 9, 0));
        createWorkoutAt("Bench press", "80 x 10", LocalDateTime.of(2026, 9, 3, 9, 0));
        createWorkoutAt("Squats", "120 x 5", LocalDateTime.of(2026, 9, 2, 9, 0));

        var history = workoutService.exerciseHistory("bench");

        assertEquals(2, history.size());
        assertEquals(new BigDecimal("80"), history.get(0).sets().get(0).getWeight());
        assertEquals(LocalDateTime.of(2026, 9, 3, 9, 0), history.get(0).performedAt());
        assertEquals(new BigDecimal("75"), history.get(1).sets().get(0).getWeight());
    }

    @Test
    void comparisonFindsPreviousOccurrenceOfTheExercise() {
        createWorkoutAt("Bench press", "75 x 10", LocalDateTime.of(2026, 8, 25, 9, 0));
        createWorkoutAt("Squats", "120 x 5", LocalDateTime.of(2026, 8, 26, 9, 0));
        WorkoutDetails second = createWorkoutAt("Bench press", "80 x 10", LocalDateTime.of(2026, 9, 3, 9, 0));

        var result = comparisonService.compare(second);

        var bench = result.comparisons().stream()
                .filter(c -> c.name().equals("Bench press")).findFirst().orElseThrow();
        assertTrue(bench.hasPrevious());
        assertEquals(new BigDecimal("75"), bench.previousSets().get(0).getWeight());
        // the previous occurrence is the workout that ran this exercise (25.08),
        // not the most recent calendar workout (26.08 Squats)
        assertEquals(LocalDateTime.of(2026, 8, 25, 9, 0), bench.previousPerformedAt());
    }

    private WorkoutDetails createWorkout(ParsedWorkout parsed) {
        return workoutService.create(parsed, Instant.parse("2026-09-03T09:00:00Z"));
    }

    private WorkoutDetails createWorkoutAt(String name, String setLine, LocalDateTime performedAt) {
        return workoutService.create(singleExercise(name, setLine),
                performedAt.toInstant(java.time.ZoneOffset.UTC));
    }

    private ParsedWorkout testWorkout() {
        return new ParsedWorkout("Bench day",
                List.of(new ParsedExercise("Bench press",
                                List.of(new ParsedSet(new BigDecimal("80"), false, 10),
                                        new ParsedSet(new BigDecimal("80"), false, 8),
                                        new ParsedSet(new BigDecimal("75"), false, 10))),
                        new ParsedExercise("Pull-ups",
                                List.of(new ParsedSet(null, true, 10)))));
    }

    private ParsedWorkout singleExercise(String name, String setLine) {
        String[] parts = setLine.split("\\s+x\\s+");
        BigDecimal weight = "bw".equalsIgnoreCase(parts[0]) ? null : new BigDecimal(parts[0]);
        boolean bodyweight = weight == null;
        return new ParsedWorkout(null,
                List.of(new ParsedExercise(name,
                        List.of(new ParsedSet(weight, bodyweight, Integer.parseInt(parts[1]))))));
    }

    private long count(String table) {
        return (Long) jdbcTemplate.queryForMap("SELECT COUNT(*) AS c FROM " + table).get("c");
    }
}