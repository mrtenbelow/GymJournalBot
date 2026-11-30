package com.example.gymtracker.parser;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorkoutParserTest {

    private final WorkoutParser parser = new WorkoutParser();

    // ---------------------------------------------------------------- valid input

    @Test
    void parsesSingleExerciseWithSeveralSets() {
        ParsedWorkout workout = parser.parse("""
                Bench press
                80 x 10
                80 x 8
                75 x 10
                """);

        assertEquals(1, workout.exercises().size());
        ParsedExercise exercise = workout.exercises().get(0);
        assertEquals("Bench press", exercise.name());
        assertEquals(List.of(
                new ParsedSet(new BigDecimal("80"), false, 10),
                new ParsedSet(new BigDecimal("80"), false, 8),
                new ParsedSet(new BigDecimal("75"), false, 10)), exercise.sets());
    }

    @Test
    void parsesBodyweightSets() {
        ParsedWorkout workout = parser.parse("""
                Pull-ups
                bw x 10
                bw x 8
                """);

        ParsedExercise exercise = workout.exercises().get(0);
        assertEquals("Pull-ups", exercise.name());
        assertTrue(exercise.sets().get(0).bodyweight());
        assertNull(exercise.sets().get(0).weight());
        assertEquals(10, exercise.sets().get(0).repetitions());
    }

    @Test
    void bodyweightKeywordIsCaseInsensitive() {
        ParsedWorkout workout = parser.parse("""
                Pull-ups
                BW x 10
                Bw x 8
                bW x 7
                """);

        ParsedExercise exercise = workout.exercises().get(0);
        assertTrue(exercise.sets().stream().allMatch(ParsedSet::bodyweight));
        assertEquals(3, exercise.sets().size());
    }

    @Test
    void parsesDecimalWeights() {
        ParsedWorkout workout = parser.parse("""
                Bench press
                80.5 x 10
                80.5 x 8
                """);

        assertEquals(new BigDecimal("80.5"), workout.exercises().get(0).sets().get(0).weight());
    }

    @Test
    void parsesDecimalCommaAsWeightSeparator() {
        ParsedWorkout workout = parser.parse("Bench press\n80,5 x 10\n");

        assertEquals(new BigDecimal("80.5"), workout.exercises().get(0).sets().get(0).weight());
    }

    @Test
    void parsesMultiplicationSignVariants() {
        ParsedWorkout workout = parser.parse("Bench press\n80 × 10\n80 х 10\n80 X 10\n");

        ParsedExercise exercise = workout.exercises().get(0);
        assertEquals(3, exercise.sets().size());
        assertEquals(new BigDecimal("80"), exercise.sets().get(0).weight());
        assertEquals(new BigDecimal("80"), exercise.sets().get(1).weight());
        assertEquals(new BigDecimal("80"), exercise.sets().get(2).weight());
    }

    @Test
    void parsesMultipleExercisesSeparatedByEmptyLines() {
        ParsedWorkout workout = parser.parse("""
                Bench press
                80 x 10

                Pull-ups
                bw x 10
                """);

        assertEquals(2, workout.exercises().size());
        assertEquals("Bench press", workout.exercises().get(0).name());
        assertEquals("Pull-ups", workout.exercises().get(1).name());
    }

    @Test
    void parsesCommentAtTheEnd() {
        ParsedWorkout workout = parser.parse("""
                Bench press
                80 x 10

                # Last set was very difficult
                """);

        assertEquals("Last set was very difficult", workout.comment());
    }

    @Test
    void parsesCommentAtTheBeginning() {
        ParsedWorkout workout = parser.parse("""
                # Leg day
                Squats
                120 x 5
                """);

        assertEquals("Leg day", workout.comment());
    }

    @Test
    void joinsMultipleCommentLines() {
        ParsedWorkout workout = parser.parse("""
                Squats
                120 x 5

                # First comment
                # Second comment
                """);

        assertEquals("First comment\nSecond comment", workout.comment());
    }

    @Test
    void normalizesExerciseNameWhitespace() {
        ParsedWorkout workout = parser.parse("Bench   press\n80 x 10\n");

        assertEquals("Bench press", workout.exercises().get(0).name());
    }

    @Test
    void handlesWindowsLineEndings() {
        ParsedWorkout workout = parser.parse("Bench press\r\n80 x 10\r\n80 x 8\r\n");

        assertEquals(2, workout.exercises().get(0).sets().size());
    }
// ---------------------------------------------------------------- invalid input

    @Test
    void rejectsEmptyText() {
        WorkoutParseException e = assertThrows(WorkoutParseException.class, () -> parser.parse("   \n  "));
        assertTrue(e.getMessage().contains("empty"));
    }

    @Test
    void rejectsSetBeforeAnyExercise() {
        WorkoutParseException e = assertThrows(WorkoutParseException.class, () -> parser.parse("80 x 10\n"));
        assertTrue(e.getMessage().contains("exercise"));
        assertEquals("80 x 10", e.getRawLine());
    }

    @Test
    void rejectsMissingRepetitions() {
        WorkoutParseException e = assertThrows(WorkoutParseException.class,
                () -> parser.parse("Bench press\n80 x\n"));
        assertTrue(e.getMessage().contains("Could not parse set"));
        assertEquals("80 x", e.getRawLine());
    }

    @Test
    void rejectsMissingWeight() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("Bench press\nx 10\n"));
    }

    @Test
    void rejectsMalformedSeparator() {
        WorkoutParseException e = assertThrows(WorkoutParseException.class,
                () -> parser.parse("Bench press\n80 / 10\n"));
        assertTrue(e.getMessage().contains("Could not parse set"));
        assertEquals("80 / 10", e.getRawLine());
    }

    @Test
    void rejectsNonNumericWeight() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("Bench press\nabc x 10\n"));
    }

    @Test
    void rejectsNonNumericRepetitions() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("Bench press\n80 x abc\n"));
    }

    @Test
    void rejectsMalformedBodyweightLine() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("Pull-ups\nbw x x\n"));
    }

    @Test
    void rejectsZeroRepetitions() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("Bench press\n80 x 0\n"));
    }

    @Test
    void rejectsExerciseWithoutSets() {
        WorkoutParseException e = assertThrows(WorkoutParseException.class,
                () -> parser.parse("Bench press\n"));
        assertTrue(e.getMessage().contains("no sets"));

        assertThrows(WorkoutParseException.class, () -> parser.parse("Bench press\n\n80 x 10\n"));
    }

    @Test
    void rejectsEmptyWorkoutWithOnlyComments() {
        assertThrows(WorkoutParseException.class, () -> parser.parse("# just a comment\n"));
    }

    @Test
    void nothingIsParsedPartiallyOnFailure() {
        // the second block is invalid -> the whole message must be rejected
        assertThrows(WorkoutParseException.class, () -> parser.parse(
                "Bench press\n80 x 10\n\nPull-ups\nbw x bad\n"));
    }

    // ---------------------------------------------------------------- structural checks

    @Test
    void preservesInputOrderOfExercisesAndSets() {
        ParsedWorkout workout = parser.parse("""
                Pull-ups
                bw x 7
                bw x 8

                Bench press
                60 x 10
                """);

        assertEquals(List.of("Pull-ups", "Bench press"),
                workout.exercises().stream().map(ParsedExercise::name).toList());
        assertEquals(List.of(7, 8), workout.exercises().get(0).sets().stream()
                .map(ParsedSet::repetitions).toList());
    }

    @Test
    void parsesWorkoutWithoutComment() {
        ParsedWorkout workout = parser.parse("Bench press\n80 x 10\n");
        assertNull(workout.comment());
    }
}