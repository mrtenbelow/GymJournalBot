# GymJournalBot

A Telegram bot for tracking gym workouts. Send a workout as plain text and the bot saves it automatically, then shows how each exercise compares with its previous performance.

The current implementation supports **exactly two allowlisted Telegram accounts** with fully isolated workout data.

---

## Features

- Log workouts with plain text (`exercise name:`, then comma-separated `weight x reps` sets)
- Optional workout date line (`Дата: dd.MM.yyyy` or `Date: dd.MM.yyyy`)
- Automatic comparison with the previous occurrence of each exercise
- Best-set trend detection (improved / unchanged / regressed / first time)
- Bodyweight sets via `bw`
- Optional workout comments via `#` lines
- Recent workout browser with inline buttons (`/training`)
- Exercise-specific history (`/exercise <name>`)
- View, edit and delete workouts (delete requires confirmation)
- Per-user data isolation enforced in every query
- SQLite persistence with foreign-key cascades
- Long messages split automatically for the Telegram limit

---

## Workout format

```text
Дата: 03.09.2026

Bench press:
80x10, 80x8, 75x10

Pull-ups:
bw x 10, bw x 8

Yates row: 40x12, 50x12, 60x12

# Good workout
```

Rules:

- The optional date line must appear **before the first exercise**.
- The first line of each exercise block is the exercise name. A trailing colon is optional and stripped from the saved name.
- Sets may follow the exercise name on the same line, or on one or more following lines, separated by commas: `weight x repetitions`.
- Each set can also be written on its own line; all three forms are accepted.
- `x`, `X`, `×` and Cyrillic `х` are accepted as the separator.
- Decimal weights may use `.` or `,` (for example `80.5`, `80,5`, or `80,5x10, 82,5x8`).
- `bw`, `BW`, `Bw`, etc. mean bodyweight.
- A line starting with `#` is a workout comment and may appear anywhere.
- Blank lines are optional and can separate exercise blocks. A blank line ends the current exercise, so do not put one between an exercise name and its sets.
- If any line is invalid, **nothing is saved**.

---

## Commands

| Command | Description |
|---|---|
| `/start` | Show help |
| `/help` | Show help |
| `/training` | List the 10 most recent workouts as buttons |
| `/exercise <name>` | Show history of an exercise (case-insensitive substring match) |
| `/cancel` | Cancel a pending edit session |

Inline buttons:

- `open:<id>` — open a workout
- `edit:<id>` — start editing
- `delete:<id>` — ask for deletion confirmation
- `confirm_delete:<id>` — delete
- `cancel_delete:<id>` — cancel deletion

---

## Tech stack

| Technology | Purpose |
|---|---|
| Java 17 | Language |
| Spring Boot 4.1.1 | Application framework |
| Spring Data JDBC | Data access |
| SQLite (`sqlite-jdbc`) | Database |
| Telegram Bots API 8.3.0 | Long-polling bot integration |
| Lombok | Boilerplate reduction |
| Maven | Build tool |
| JUnit 5 + Mockito | Tests |

---

## Architecture

```text
Telegram update
      |
      v
TelegramUpdateHandler  (allowlist check, routing)
      |
      +--> WorkoutParser            text -> ParsedWorkout
      |
      +--> WorkoutService           create / read / update / delete, owner-scoped
      |       |
      |       +--> WorkoutRepository
      |       +--> ExerciseRepository
      |       +--> WorkoutSetRepository
      |
      +--> WorkoutComparisonService previous-occurrence lookup
      |
      +--> Formatters               data -> Telegram text
      |
      +--> TelegramGateway          transport abstraction
```

The parser and comparison service do not depend on Telegram.

---

## Package structure

```text
src/main/java/com/example/gymtracker/
├── GymTrackerApplication.java
├── common/
│   └── TextChunker.java
├── comparison/
│   ├── BestSetTrend.java
│   ├── ComparisonResult.java
│   ├── ExerciseComparison.java
│   ├── ExerciseWithPerformedAt.java
│   └── WorkoutComparisonService.java
├── config/
│   ├── DatabaseConfig.java
│   ├── DatabaseMigrationRunner.java
│   ├── GymProperties.java
│   ├── TelegramAccessService.java
│   ├── TelegramBotConfig.java
│   ├── TelegramConfigValidator.java
│   └── TelegramProperties.java
├── parser/
│   ├── ParsedExercise.java
│   ├── ParsedSet.java
│   ├── ParsedWorkout.java
│   ├── WorkoutParseException.java
│   └── WorkoutParser.java
├── telegram/
│   ├── EditSessionStore.java
│   ├── GymTrackerBot.java
│   ├── InlineButton.java
│   ├── TelegramGateway.java
│   ├── TelegramGatewayImpl.java
│   ├── TelegramMessagingException.java
│   ├── TelegramUpdateHandler.java
│   ├── command/
│   │   ├── CommandHandler.java
│   │   ├── ExerciseCommandHandler.java
│   │   └── TrainingCommandHandler.java
│   └── formatter/
│       ├── ComparisonFormatter.java
│       └── WorkoutFormatter.java
└── workout/
    ├── application/
    │   ├── WorkoutNotFoundException.java
    │   └── WorkoutService.java
    ├── domain/
    │   ├── Exercise.java
    │   ├── ExerciseHistoryEntry.java
    │   ├── Workout.java
    │   ├── WorkoutDetails.java
    │   ├── WorkoutSet.java
    │   └── WorkoutSummary.java
    └── persistence/
        ├── ExerciseRepository.java
        ├── WorkoutRepository.java
        └── WorkoutSetRepository.java

src/main/resources/
├── application.yml
└── schema.sql
```

---

## Data model

Three tables:

```text
workout
  └── workout_exercise
          └── workout_set
```

- `workout` — one row per workout, owned by `telegram_user_id`
- `workout_exercise` — one row per exercise inside a workout
- `workout_set` — one row per set

Foreign keys use `ON DELETE CASCADE`. `PRAGMA foreign_keys = ON` is set for every pooled connection.

Indexes:

- `idx_workout_user_performed_at` on `workout (telegram_user_id, performed_at, id)`
- `idx_exercise_workout` on `workout_exercise (workout_id)`
- `idx_set_exercise` on `workout_set (exercise_id)`
- `idx_exercise_name` on `workout_exercise (name)`

`schema.sql` is idempotent (`CREATE TABLE IF NOT EXISTS`) and never drops existing data. Schema versioning uses SQLite `PRAGMA user_version`. `DatabaseMigrationRunner` implements migration V1 (add `telegram_user_id`, backfill legacy rows, create the owner/date index) and runs before the bot starts polling.

---

## Configuration

Environment variables:

| Variable | Required | Default | Description |
|---|---|---|---|
| `TELEGRAM_BOT_TOKEN` | Yes (production) | empty | Bot token from BotFather |
| `TELEGRAM_BOT_USERNAME` | No | empty | Currently unused by long polling |
| `TELEGRAM_ALLOWED_USER_IDS` | Yes | empty | Exactly two unique positive Telegram user IDs, comma-separated |
| `GYM_DATABASE_URL` | No | `jdbc:sqlite:gym-tracker.db` | SQLite JDBC URL |
| `GYM_TIME_ZONE` | No | `UTC` | Time zone used for "today" when no date line is supplied |

Example:

```bash
export TELEGRAM_BOT_TOKEN="123456:ABC..."
export TELEGRAM_ALLOWED_USER_IDS="111111111,222222222"
export GYM_DATABASE_URL="jdbc:sqlite:/opt/gymjournal/data/gym-tracker.db"
export GYM_TIME_ZONE="Europe/Moscow"
```

> **Constraint:** `TelegramConfigValidator` requires **exactly two** allowed user IDs. A missing, empty, duplicate, or non-positive list prevents startup. No default IDs are shipped.

### Local development profile

For local runs you can keep the values in `config/application-local.yml` instead of setting environment variables. The file is ignored by Git because it contains the bot token:

```yaml
spring:
  datasource:
    url: "jdbc:sqlite:C:/Users/User/IdeaProjects/GymJournalBot/gym-tracker-dev.db"

telegram:
  bot-token: "123456:ABC..."
  allowed-user-ids:
    - 111111111
    - 222222222

gym:
  time-zone: Europe/Moscow
```

Activate it with:

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local
```

In IntelliJ, add this to the run configuration's program arguments:

```text
--spring.profiles.active=local
```

Set the working directory to the project root so `config/application-local.yml` is found. SQLite creates `gym-tracker-dev.db` automatically; the parent directory only needs to exist.

> Use a separate development bot token, or stop the VPS service while running locally. Telegram allows only one long-polling consumer per bot token.

---

## Build and run

```bash
# Run tests
./mvnw test

# Build the executable jar
./mvnw clean package

# Run locally
./mvnw spring-boot:run
```

Run the packaged jar:

```bash
java -jar target/GymJournalBot-0.0.1-SNAPSHOT.jar
```

### Build status

`./mvnw clean package` succeeds with **94 tests, 0 failures, 0 errors**. The packaged jar is written to `target/GymJournalBot-0.0.1-SNAPSHOT.jar`.

---

## Deployment (VPS)

### 1. Prerequisites

- JDK 17 or newer
- `sqlite3` CLI for backups/inspection
- A Linux user for the service (for example `gymjournal`)

### 2. Layout

```bash
sudo useradd --system --home /opt/gymjournal --shell /usr/sbin/nologin gymjournal
sudo mkdir -p /opt/gymjournal/data /opt/gymjournal/backups
sudo chown -R gymjournal:gymjournal /opt/gymjournal
```

Place the jar at `/opt/gymjournal/GymJournalBot.jar`.

### 3. Environment file

Create `/opt/gymjournal/gymjournal.env`:

```bash
TELEGRAM_BOT_TOKEN=123456:ABC...
TELEGRAM_ALLOWED_USER_IDS=111111111,222222222
GYM_DATABASE_URL=jdbc:sqlite:/opt/gymjournal/data/gym-tracker.db
GYM_TIME_ZONE=Europe/Moscow
```

```bash
sudo chown gymjournal:gymjournal /opt/gymjournal/gymjournal.env
sudo chmod 600 /opt/gymjournal/gymjournal.env
```

### 4. systemd unit

`/etc/systemd/system/gymjournal.service`:

```ini
[Unit]
Description=GymJournalBot Telegram bot
After=network-online.target
Wants=network-online.target

[Service]
User=gymjournal
Group=gymjournal
WorkingDirectory=/opt/gymjournal
EnvironmentFile=/opt/gymjournal/gymjournal.env
ExecStart=/usr/bin/java -jar /opt/gymjournal/GymJournalBot.jar
Restart=on-failure
RestartSec=5
SuccessExitStatus=143

[Install]
WantedBy=multi-user.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now gymjournal
sudo journalctl -u gymjournal -f
```

No inbound port is required: the bot uses Telegram long polling (outbound HTTPS only).

### 5. Backup

Stop the service before a plain file copy, or use SQLite's online backup command:

```bash
sudo systemctl stop gymjournal
sqlite3 /opt/gymjournal/data/gym-tracker.db \
  ".backup '/opt/gymjournal/backups/gym-tracker-$(date +%F-%H%M%S).db'"
LATEST=$(ls -t /opt/gymjournal/backups/gym-tracker-*.db | head -n1)
sqlite3 "$LATEST" "PRAGMA integrity_check;"
sudo systemctl start gymjournal
```

Restore by stopping the service, replacing the database file, and starting it again.

---

## Pre-deployment checklist

The critical audit findings have been fixed:

- [x] `schema.sql` is idempotent; restarts no longer delete data.
- [x] Previous-exercise lookup uses a Spring Data JDBC projection, avoiding the SQLite `DATETIME` cast bug.
- [x] Test suite is green (94 tests, 0 failures).
- [x] Hard-coded allowed user IDs removed from `application.yml`.
- [x] Migrations run before the bot starts polling.
- [x] No-op timezone conversion removed from the update handler.

Before starting the service on the VPS, verify:

- [ ] `TELEGRAM_BOT_TOKEN` is set and kept out of version control.
- [ ] `TELEGRAM_ALLOWED_USER_IDS` contains exactly two unique positive IDs.
- [ ] `GYM_DATABASE_URL` is an absolute path in an existing, writable directory.
- [ ] `GYM_TIME_ZONE` matches your locale.
- [ ] A backup/restore procedure is configured and tested.
- [ ] Logs are visible via `journalctl -u gymjournal -f`.
- [ ] The jar was built with `./mvnw clean package` (tests included).
- [ ] After the first start, send a workout, restart the service, and confirm the workout still exists.

---

## Known limitations

- **Weighted vs bodyweight comparison:** any weighted set is ranked above any bodyweight set, so a transition such as `bw x 10` → `10 x 5` may not represent real progress.
- **In-memory edit sessions:** pending edits are lost on restart and expire after 30 minutes.
- **N+1 queries:** recent workouts and exercise history load related rows in separate queries. Acceptable for a two-user dataset.
- **SQLite dialect:** the custom dialect extends the H2 dialect as a workaround.
- **Two users only:** the allowlist is validated as exactly two IDs.
- **No time-of-day input:** explicit dates are stored at `00:00`.
- **No charts/analytics yet:** the data model supports them, but they are not implemented.

---

## Documentation

- [`spec.md`](spec.md) — functional and technical specification
- [`DOCUMENTATION.md`](DOCUMENTATION.md) — longer implementation documentation
- [`IMPLEMENTATION_REPORT.md`](IMPLEMENTATION_REPORT.md) — multi-user/date/migration implementation report
- [`GymJournalBot_Implementation_Plan_and_Code_Review.md`](GymJournalBot_Implementation_Plan_and_Code_Review.md) — original plan and review

Some of these documents predate the latest code changes and may still claim a green test suite. Use this README and `spec.md` as the current source of truth.

---

## License

No license has been declared yet.
