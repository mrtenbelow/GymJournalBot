package com.example.gymtracker.parser;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Converts raw Telegram workout text into a {@link ParsedWorkout}.
 *
 * <p>The parser is deliberately free of any dependency on Telegram, SQLite or Spring
 * infrastructure — {@code @Component} only makes it reachable for dependency injection.
 *
 * <p>Input format:
 * <pre>
 * Bench press
 * 80 x 10
 * 80 x 8
 *
 * Pull-ups
 * bw x 10
 *
 * # optional comment
 * </pre>
 */
@Component
public class WorkoutParser {

    /**
     * A strictly valid set line: {@code weight x repetitions} or {@code bw x repetitions}.
     * {@code x} may be written as {@code x}, {@code X}, {@code ×} or {@code х}, the weight as
     * a decimal number using {@code .} or {@code ,} as the separator.
     */
    private static final Pattern SET_PATTERN = Pattern.compile(
            "(?i)^\\s*(\\d{1,6}(?:[.,]\\d{1,4})?|bw)\\s*[xх×]\\s*(\\d{1,4})\\s*$");

    /**
     * A line that looks like a (possibly malformed) set attempt and therefore must be parsed
     * as a set — otherwise lines such as {@code 80 kg} or {@code x 10} would silently become
     * exercise names. Everything else is treated as an exercise name.
     */
    private static final Pattern SET_ATTEMPT = Pattern.compile(
            "(?i)^\\s*(\\d{1,6}(?:[.,]\\d{1,4})?|[xх×]|bw(?:\\s|$))|.*\\S\\s[xх×]\\s\\S");

    public ParsedWorkout parse(String text) {
        if (text == null || text.isBlank()) {
            throw new WorkoutParseException("Workout is empty." + expectedFormat());
        }

        List<String> commentLines = new ArrayList<>();
        List<ParsedExercise> exercises = new ArrayList<>();

        String currentName = null;
        List<ParsedSet> currentSets = null;

        for (String rawLine : text.split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                currentName = finishExercise(exercises, currentName, currentSets);
                continue;
            }
            if (line.startsWith("#")) {
                commentLines.add(line.substring(1).trim());
                continue;
            }
            if (isSetAttempt(line)) {
                if (currentName == null) {
                    throw new WorkoutParseException(
                            "Set found before any exercise:\n\n" + line
                                    + "\n\nExpected:\nexercise name\nweight x repetitions", line);
                }
                currentSets.add(parseSet(line));
            } else {
                currentName = finishExercise(exercises, currentName, currentSets);
                currentName = normalizeName(line);
                currentSets = new ArrayList<>();
            }
        }
        finishExercise(exercises, currentName, currentSets);

        if (exercises.isEmpty()) {
            throw new WorkoutParseException("No exercises found." + expectedFormat());
        }

        String comment = commentLines.isEmpty() ? null : String.join("\n", commentLines);
        return new ParsedWorkout(comment, exercises);
    }

    private String finishExercise(List<ParsedExercise> exercises, String currentName, List<ParsedSet> currentSets) {
        if (currentName == null) {
            return null;
        }
        if (currentSets == null || currentSets.isEmpty()) {
            throw new WorkoutParseException(
                    "Exercise \"" + currentName + "\" has no sets." + expectedFormat());
        }
        exercises.add(new ParsedExercise(currentName, List.copyOf(currentSets)));
        return null;
    }

    private ParsedSet parseSet(String line) {
        Matcher matcher = SET_PATTERN.matcher(line);
        if (!matcher.matches()) {
            throw new WorkoutParseException(
                    "Could not parse set:\n\n" + line + "\n\nExpected:\nweight x repetitions"
                            + "\n\nExample:\n80 x 10", line);
        }
        String weightToken = matcher.group(1);
        int repetitions = Integer.parseInt(matcher.group(2));

        if (repetitions < 1) {
            throw new WorkoutParseException(
                    "Repetitions must be a positive integer:\n\n" + line, line);
        }
        if ("bw".equalsIgnoreCase(weightToken)) {
            return new ParsedSet(null, true, repetitions);
        }
        BigDecimal weight = new BigDecimal(weightToken.replace(',', '.'));
        if (weight.signum() <= 0) {
            throw new WorkoutParseException(
                    "Weight must be a positive number:\n\n" + line, line);
        }
        return new ParsedSet(weight, false, repetitions);
    }

    private boolean isSetAttempt(String line) {
        return SET_ATTEMPT.matcher(line).find();
    }

    private String normalizeName(String line) {
        String name = line.trim().replaceAll("\\s+", " ");
        if (name.isEmpty()) {
            throw new WorkoutParseException("Exercise name is empty.");
        }
        return name;
    }

    private String expectedFormat() {
        return "\n\nExpected:\nexercise name\nweight x repetitions";
    }
}