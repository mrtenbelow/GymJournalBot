package com.example.gymtracker.parser;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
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
 * [Дата: dd.MM.yyyy | Date: dd.MM.yyyy]
 * Bench press:
 * 80x10, 80x8, 75x10
 *
 * Yates row: 40x12, 50x12, 60x12
 *
 * Pull-ups:
 * bw x 10
 *
 * # optional comment
 * </pre>
 *
 * <p>The exercise name may end with a colon. Sets can follow on the same line or
 * on one or more following lines, separated by commas (whitespace is optional).
 * The older one-set-per-line format is also accepted:
 * <pre>
 * Bench press
 * 80 x 10
 * 80 x 8
 * </pre>
 */
@Component
public class WorkoutParser {

    /**
     * A single set token: {@code weight x repetitions} or {@code bw x repetitions}.
     * {@code x} may be written as {@code x}, {@code X}, {@code ×} or {@code х}, the weight as
     * a decimal number using {@code .} or {@code ,} as the separator.
     *
     * <p>This pattern is deliberately not anchored so a line can contain several
     * comma-separated set tokens.
     */
    private static final Pattern SET_PATTERN = Pattern.compile(
            "(?i)(\\d{1,6}(?:[.,]\\d{1,4})?|bw)\\s*[xх×]\\s*(\\d{1,4})");

    /**
     * Separator between two set tokens on the same line: commas and/or whitespace.
     */
    private static final Pattern SET_SEPARATOR_PATTERN = Pattern.compile("[\\s,]+");

    /**
     * The multiplication marker used by every set token.
     */
    private static final Pattern MULTIPLICATION_PATTERN = Pattern.compile("[xXхХ×]");

    /**
     * Allowed leading/trailing text around a set list.
     */
    private static final Pattern SET_EDGE_PATTERN = Pattern.compile("[\\s,]*");

    /**
     * A line that looks like a (possibly malformed) set attempt and therefore must be parsed
     * as a set — otherwise lines such as {@code 80 kg} or {@code x 10} would silently become
     * exercise names. Everything else is treated as an exercise name.
     */
    private static final Pattern SET_ATTEMPT = Pattern.compile(
            "(?i)^\\s*(\\d{1,6}(?:[.,]\\d{1,4})?|[xх×]|bw(?:\\s|$))|.*\\S\\s[xх×]\\s\\S");

    /**
     * Regex for parsing a date in dd.MM.yyyy format.
     */
    private static final Pattern DATE_ONLY_PATTERN = Pattern.compile(
            "(\\d{2})\\.(\\d{2})\\.(\\d{4})");

    public ParsedWorkout parse(String text) {
        if (text == null || text.isBlank()) {
            throw new WorkoutParseException("Workout is empty." + expectedFormat());
        }

        List<String> commentLines = new ArrayList<>();
        List<ParsedExercise> exercises = new ArrayList<>();
        LocalDate workoutDate = null;
        boolean dateFound = false;

        String currentName = null;
        List<ParsedSet> currentSets = null;
        boolean exercisesStarted = false;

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
            // Check for date line only before first exercise
            if (!exercisesStarted) {
                LocalDate parsedDate = tryParseDateLine(line);
                if (parsedDate != null) {
                    if (dateFound) {
                        throw new WorkoutParseException(
                                "Multiple date lines found. Only one date is allowed."
                                        + "\n\nExpected:\nДата: 25.11.2026\n\nexercise name:\nweight x repetitions, weight x repetitions", line);
                    }
                    workoutDate = parsedDate;
                    dateFound = true;
                    continue;
                }
            }

            ParsedExercise inlineExercise = tryParseInlineExercise(line);
            if (inlineExercise != null) {
                currentName = finishExercise(exercises, currentName, currentSets);
                currentName = inlineExercise.name();
                currentSets = new ArrayList<>(inlineExercise.sets());
                exercisesStarted = true;
                continue;
            }

            if (isSetAttempt(line)) {
                if (currentName == null) {
                    throw new WorkoutParseException(
                            "Set found before any exercise:\n\n" + line
                                    + "\n\nExpected:\nexercise name:\nweight x repetitions, weight x repetitions", line);
                }
                currentSets.addAll(parseSets(line));
            } else {
                currentName = finishExercise(exercises, currentName, currentSets);
                currentName = normalizeName(line);
                currentSets = new ArrayList<>();
                exercisesStarted = true;
            }
        }
        finishExercise(exercises, currentName, currentSets);

        if (exercises.isEmpty()) {
            throw new WorkoutParseException("No exercises found." + expectedFormat());
        }

        String comment = commentLines.isEmpty() ? null : String.join("\n", commentLines);
        return new ParsedWorkout(workoutDate, comment, exercises);
    }

    private LocalDate tryParseDateLine(String line) {
        // Check if line starts with "Дата:" or "Date:" (case-insensitive)
        String lowerLine = line.toLowerCase();
        String datePrefix;
        if (lowerLine.startsWith("дата:")) {
            datePrefix = "дата:";
        } else if (lowerLine.startsWith("date:")) {
            datePrefix = "date:";
        } else {
            return null;
        }
        
        // Extract the part after the prefix
        String afterPrefix = line.substring(datePrefix.length()).trim();
        
        // Try to parse as dd.MM.yyyy
        Matcher matcher = DATE_ONLY_PATTERN.matcher(afterPrefix);
        if (!matcher.matches()) {
            throw new WorkoutParseException(
                    "Invalid date format:\n\n" + afterPrefix
                            + "\n\nExpected:\nДата: 25.11.2026", line);
        }
        
        try {
            int day = Integer.parseInt(matcher.group(1));
            int month = Integer.parseInt(matcher.group(2));
            int year = Integer.parseInt(matcher.group(3));
            return LocalDate.of(year, month, day);
        } catch (DateTimeParseException e) {
            throw new WorkoutParseException(
                    "Invalid date format:\n\n" + afterPrefix
                            + "\n\nExpected:\nДата: 25.11.2026", line);
        } catch (java.time.DateTimeException e) {
            throw new WorkoutParseException(
                    "Invalid date format:\n\n" + afterPrefix
                            + "\n\nExpected:\nДата: 25.11.2026", line);
        }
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

    /**
     * Parses a line such as {@code Yates row: 40x12, 50x12} as one complete exercise.
     *
     * @return the parsed exercise, or {@code null} when the line is not in this form
     */
    private ParsedExercise tryParseInlineExercise(String line) {
        int colon = line.lastIndexOf(':');
        if (colon <= 0) {
            return null;
        }
        String namePart = line.substring(0, colon).trim();
        String setsPart = line.substring(colon + 1).trim();
        if (namePart.isEmpty() || setsPart.isEmpty() || !looksLikeSetList(setsPart)) {
            return null;
        }
        return new ParsedExercise(normalizeName(namePart), List.copyOf(parseSets(setsPart)));
    }

    private boolean looksLikeSetList(String text) {
        return MULTIPLICATION_PATTERN.matcher(text).find()
                && SET_ATTEMPT.matcher(text).find();
    }

    private List<ParsedSet> parseSets(String line) {
        List<ParsedSet> sets = new ArrayList<>();
        Matcher matcher = SET_PATTERN.matcher(line);
        int lastEnd = 0;
        boolean first = true;

        while (matcher.find()) {
            String separator = line.substring(lastEnd, matcher.start());
            boolean validSeparator = first
                    ? separator.isBlank()
                    : SET_SEPARATOR_PATTERN.matcher(separator).matches();
            if (!validSeparator) {
                throw unparseableSet(line);
            }
            sets.add(parseSet(matcher.group(1), matcher.group(2), line));
            lastEnd = matcher.end();
            first = false;
        }

        if (sets.isEmpty() || !SET_EDGE_PATTERN.matcher(line.substring(lastEnd)).matches()) {
            throw unparseableSet(line);
        }
        return sets;
    }

    private ParsedSet parseSet(String weightToken, String repetitionsToken, String line) {
        int repetitions = Integer.parseInt(repetitionsToken);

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

    private WorkoutParseException unparseableSet(String line) {
        return new WorkoutParseException(
                "Could not parse set:\n\n" + line + "\n\nExpected:\nweight x repetitions"
                        + "\n\nExample:\n80 x 10"
                        + "\n\nMultiple sets on one line:\n80x10, 80x8, 75x10", line);
    }

    private boolean isSetAttempt(String line) {
        return SET_ATTEMPT.matcher(line).find();
    }

    private String normalizeName(String line) {
        String name = line.trim().replaceAll("\\s+", " ");
        if (name.endsWith(":")) {
            name = name.substring(0, name.length() - 1).trim();
        }
        if (name.isEmpty()) {
            throw new WorkoutParseException("Exercise name is empty.");
        }
        return name;
    }

    private String expectedFormat() {
        return "\n\nExpected:\nДата: 25.11.2026\nexercise name:\nweight x repetitions, weight x repetitions";
    }
}
