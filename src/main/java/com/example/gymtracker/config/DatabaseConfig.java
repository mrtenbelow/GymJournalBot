package com.example.gymtracker.config;

import com.example.gymtracker.comparison.ExerciseWithPerformedAt;
import com.example.gymtracker.workout.domain.Exercise;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.data.convert.ReadingConverter;
import org.springframework.data.convert.WritingConverter;
import org.springframework.data.jdbc.core.convert.JdbcCustomConversions;
import org.springframework.data.jdbc.core.dialect.JdbcDialect;
import org.springframework.data.jdbc.core.dialect.JdbcH2Dialect;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

/**
 * Database/application time configuration.
 *
 * <p>The {@link Clock} is exposed as a Spring bean so that the "current time" can be replaced
 * with a fixed clock in tests and is used consistently across the application.
 *
 * <p>SQLite is not natively supported by Spring Data JDBC's dialect resolver, so a custom
 * {@link JdbcDialect} is provided. We extend {@link JdbcH2Dialect} because its SQL rendering
 * (pagination, identifier quoting) and identity generation via {@code getGeneratedKeys()}
 * work correctly with SQLite.
 */
@Configuration
public class DatabaseConfig {

    private final GymProperties gymProperties;

    public DatabaseConfig(GymProperties gymProperties) {
        this.gymProperties = gymProperties;
    }

    @Bean
    public Clock clock() {
        ZoneId zoneId = gymProperties.getTimeZone() != null
                ? ZoneId.of(gymProperties.getTimeZone())
                : ZoneId.systemDefault();
        return Clock.system(zoneId);
    }

    @Bean
    public JdbcDialect jdbcDialect() {
        return new SQLiteDialect();
    }

    /**
     * Minimal Spring Data JDBC dialect for SQLite. Extends {@link JdbcH2Dialect} to inherit
     * standard SQL rendering, pagination, and identity generation that work correctly
     * with SQLite, avoiding method signature clashes between Relational and JDBC dialects.
     */
    private static class SQLiteDialect extends JdbcH2Dialect {
        // H2Dialect already implements JdbcDialect and provides the necessary
        // LimitClause, LockClause, and ArraySupport defaults that SQLite supports.
    }

    /**
     * Converters for Spring Data JDBC + SQLite.
     * SQLite stores booleans as INTEGER (0/1), so we need explicit converters
     * to map between Java {@code boolean} and SQLite {@code Integer}.
     */
    @Bean
    public JdbcCustomConversions jdbcCustomConversions() {
        return new JdbcCustomConversions(List.of(
                new IntegerToBooleanConverter(),
                new BooleanToIntegerConverter(),
                new ExerciseWithPerformedAtConverter()
        ));
    }

    @ReadingConverter
    static class IntegerToBooleanConverter implements Converter<Integer, Boolean> {
        @Override
        public Boolean convert(Integer source) {
            return source != null && source != 0;
        }
    }

    @WritingConverter
    static class BooleanToIntegerConverter implements Converter<Boolean, Integer> {
        @Override
        public Integer convert(Boolean source) {
            return source != null && source ? 1 : 0;
        }
    }

    @ReadingConverter
    static class ExerciseWithPerformedAtConverter implements Converter<Map<String, Object>, ExerciseWithPerformedAt> {
        @Override
        public ExerciseWithPerformedAt convert(Map<String, Object> source) {
            Exercise exercise = new Exercise(
                    ((Number) source.get("exercise_id")).longValue(),
                    ((Number) source.get("workout_id")).longValue(),
                    (String) source.get("name"),
                    ((Number) source.get("position")).intValue()
            );
            LocalDateTime performedAt = (LocalDateTime) source.get("performed_at");
            return new ExerciseWithPerformedAt(exercise, performedAt);
        }
    }
}
