package com.example.gymtracker.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Runs database migrations before the Telegram bot starts accepting updates.
 *
 * <p>Uses {@code PRAGMA user_version} to track migration state. Each migration
 * is idempotent — running it twice has no additional effect.
 */
@Component
@DependsOnDatabaseInitialization
public class DatabaseMigrationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseMigrationRunner.class);
    private static final int CURRENT_VERSION = 1;

    private final JdbcTemplate jdbcTemplate;
    private final TelegramProperties telegramProperties;

    public DatabaseMigrationRunner(JdbcTemplate jdbcTemplate, TelegramProperties telegramProperties) {
        this.jdbcTemplate = jdbcTemplate;
        this.telegramProperties = telegramProperties;
    }

    @PostConstruct
    public void runMigrations() {
        int currentVersion = getCurrentVersion();
        log.info("Current schema version: {}, target version: {}", currentVersion, CURRENT_VERSION);

        if (currentVersion < CURRENT_VERSION) {
            migrateV1();
            setCurrentVersion(CURRENT_VERSION);
            log.info("Migration to version {} completed successfully", CURRENT_VERSION);
        } else if (currentVersion == CURRENT_VERSION) {
            log.info("Schema is already at version {}; no migration needed", CURRENT_VERSION);
            // Still ensure index exists for fresh databases
            ensureIndex();
        } else {
            log.warn("Schema version {} is newer than expected {}. Skipping migrations.", currentVersion, CURRENT_VERSION);
        }
    }

    private int getCurrentVersion() {
        Integer version = jdbcTemplate.queryForObject("PRAGMA user_version", Integer.class);
        return version != null ? version : 0;
    }

    private void setCurrentVersion(int version) {
        jdbcTemplate.execute("PRAGMA user_version = " + version);
    }

    private void migrateV1() {
        log.info("Running migration V1: add telegram_user_id column and backfill legacy data");

        // Check if column already exists
        boolean columnExists = hasColumn("workout", "telegram_user_id");

        if (!columnExists) {
            // Add nullable column to existing table
            jdbcTemplate.execute("ALTER TABLE workout ADD COLUMN telegram_user_id INTEGER");
            log.info("Added telegram_user_id column to workout table");

            // Backfill NULL values with the first allowed user ID
            Long firstUserId = telegramProperties.getFirstAllowedUserId();
            if (firstUserId != null) {
                int updated = jdbcTemplate.update(
                        "UPDATE workout SET telegram_user_id = ? WHERE telegram_user_id IS NULL",
                        firstUserId);
                log.info("Backfilled {} legacy workout rows with user ID {}", updated, firstUserId);

                // Verify no NULLs remain
                Integer nullCount = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM workout WHERE telegram_user_id IS NULL", Integer.class);
                if (nullCount != null && nullCount > 0) {
                    throw new IllegalStateException("Migration V1 failed: " + nullCount + " workout rows still have NULL telegram_user_id");
                }
            } else {
                throw new IllegalStateException("Migration V1 failed: no first allowed user ID configured");
            }
        } else {
            log.info("telegram_user_id column already exists in workout table");
        }

        ensureIndex();
    }

    private void ensureIndex() {
        boolean indexExists = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'idx_workout_user_performed_at'",
                Integer.class) != 0;
        if (!indexExists) {
            jdbcTemplate.execute("CREATE INDEX idx_workout_user_performed_at ON workout (telegram_user_id, performed_at, id)");
            log.info("Created index idx_workout_user_performed_at");
        } else {
            log.info("Index idx_workout_user_performed_at already exists");
        }
    }

    private boolean hasColumn(String table, String column) {
        List<?> rows = jdbcTemplate.queryForList("PRAGMA table_info(" + table + ")");
        return rows.stream().anyMatch(row -> {
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> map = (java.util.Map<String, Object>) row;
            return column.equals(map.get("name"));
        });
    }
}
