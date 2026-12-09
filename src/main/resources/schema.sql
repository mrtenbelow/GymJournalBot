-- Gym tracker bot schema (SQLite)
--
-- This script is idempotent and must never drop existing data.
-- Schema upgrades are handled by DatabaseMigrationRunner using PRAGMA user_version.
-- The owner/date index is created by the migration runner after it has ensured
-- that the legacy `telegram_user_id` column exists.

CREATE TABLE IF NOT EXISTS workout (
    id               INTEGER PRIMARY KEY,
    telegram_user_id INTEGER NOT NULL,
    performed_at     DATETIME NOT NULL,
    comment          TEXT,
    created_at       DATETIME NOT NULL,
    updated_at       DATETIME NOT NULL
);

CREATE TABLE IF NOT EXISTS workout_exercise (
    id         INTEGER PRIMARY KEY,
    workout_id INTEGER NOT NULL,
    name       TEXT NOT NULL,
    position   INTEGER NOT NULL,
    CONSTRAINT fk_exercise_workout FOREIGN KEY (workout_id)
        REFERENCES workout (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS workout_set (
    id          INTEGER PRIMARY KEY,
    exercise_id INTEGER NOT NULL,
    position    INTEGER NOT NULL,
    weight      DECIMAL(10, 2),
    bodyweight  BOOLEAN NOT NULL DEFAULT 0,
    repetitions INTEGER NOT NULL,
    CONSTRAINT fk_set_exercise FOREIGN KEY (exercise_id)
        REFERENCES workout_exercise (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_exercise_workout ON workout_exercise (workout_id);
CREATE INDEX IF NOT EXISTS idx_set_exercise ON workout_set (exercise_id);
CREATE INDEX IF NOT EXISTS idx_exercise_name ON workout_exercise (name);
