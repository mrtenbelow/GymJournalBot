-- Gym tracker bot schema (SQLite)

DROP TABLE IF EXISTS workout_set;
DROP TABLE IF EXISTS workout_exercise;
DROP TABLE IF EXISTS workout;

CREATE TABLE workout (
    id               INTEGER PRIMARY KEY,
    telegram_user_id INTEGER NOT NULL,
    performed_at     DATETIME NOT NULL,
    comment          TEXT,
    created_at       DATETIME NOT NULL,
    updated_at       DATETIME NOT NULL
);

CREATE INDEX idx_workout_user_performed_at
    ON workout (telegram_user_id, performed_at, id);

CREATE TABLE workout_exercise (
    id         INTEGER PRIMARY KEY,
    workout_id INTEGER NOT NULL,
    name       TEXT NOT NULL,
    position   INTEGER NOT NULL,
    CONSTRAINT fk_exercise_workout FOREIGN KEY (workout_id)
        REFERENCES workout (id) ON DELETE CASCADE
);

CREATE TABLE workout_set (
    id          INTEGER PRIMARY KEY,
    exercise_id INTEGER NOT NULL,
    position    INTEGER NOT NULL,
    weight      DECIMAL(10, 2),
    bodyweight  BOOLEAN NOT NULL DEFAULT 0,
    repetitions INTEGER NOT NULL,
    CONSTRAINT fk_set_exercise FOREIGN KEY (exercise_id)
        REFERENCES workout_exercise (id) ON DELETE CASCADE
);

CREATE INDEX idx_exercise_workout ON workout_exercise (workout_id);
CREATE INDEX idx_set_exercise ON workout_set (exercise_id);
CREATE INDEX idx_exercise_name ON workout_exercise (name);