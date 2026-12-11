# Telegram Gym Tracker Bot — Project Specification

> **Status:** MVP implemented. `./mvnw clean package` succeeds with 94 tests passing. See §9 for the pre-deployment checklist.

---

## 1. Functional requirements

### 1.1 Users and access control

- The bot is designed for a very small, fixed set of users.
- The current implementation accepts **exactly two** Telegram user IDs, configured through `TELEGRAM_ALLOWED_USER_IDS`.
- There is no registration or login flow.
- Access control uses the numeric Telegram sender ID:
  - `message.getFrom().getId()`
  - `callbackQuery.getFrom().getId()`
- An update from an unauthorized user is silently ignored (no reply).
- Only private chats are processed. Messages and callbacks from groups are ignored.
- Every workout query is scoped by `telegram_user_id`. A user cannot read, edit, or delete another user's workout even by guessing an ID.
- The allowlist is validated at startup. An empty, missing, malformed, duplicate, or non-positive list prevents the application from starting.

### 1.2 Adding a workout

A complete workout is sent as one ordinary text message.

Example:

```text
Дата: 03.09.2026

Bench press:
80x10, 80x8, 75x10

Pull-ups:
bw x 10, bw x 8, bw x 7

Yates row: 40x12, 50x12, 60x12

# Good workout
```

Rules:

- An optional date line may appear **before the first exercise**:
  - `Дата: dd.MM.yyyy`
  - `Date: dd.MM.yyyy`
  - Case-insensitive prefix; strict `dd.MM.yyyy` value.
- The first line of an exercise block is the exercise name. A trailing colon is optional and stripped from the saved name.
- Sets in the format `weight x repetitions` may follow on the same line after the colon, or on one or more following lines.
- Sets on one line are separated by commas. Whitespace around commas is optional.
- Multiple set lines per exercise are also accepted.
- The one-set-per-line legacy format remains supported.
- The separator may be `x`, `X`, `×`, or Cyrillic `х`.
- Weight may use `.` or `,` as the decimal separator, including in comma-separated set lists.
- `bw`, `BW`, `Bw`, etc. mean bodyweight.
- The number of exercises and sets is unlimited.
- Blank lines are optional and separate exercise blocks. A blank line ends the current exercise, so it must not appear between an exercise name and its sets.
- A line beginning with `#` is an optional workout comment and may appear anywhere.
- If no date line is supplied, the workout date is the current date/time in the configured time zone.
- Invalid input must not result in a partially saved workout.
- A parse error must report the offending line and the expected format.

Accepted set examples:

```text
80 x 10
80.5 x 8
80,5 x 8
bw x 12
BW x 12
30x10, 40x10, 50x8
bw x 10, bw x 8
80,5x10, 82,5x8
```

Rejected set examples:

```text
80 kg          (missing repetitions and separator)
80             (missing repetitions)
x 10           (missing weight)
abc x 10       (non-numeric weight)
80 x abc       (non-numeric repetitions)
0 x 10         (weight must be positive)
80 x 0         (repetitions must be positive)
```

### 1.3 Automatic comparison

After a valid workout is received:

1. Parse it.
2. Validate it.
3. Save it automatically — there is no "Save?" confirmation.
4. For every exercise, find its previous occurrence.
5. Show the current result and the previous result.

Comparison is against the previous execution of the same exercise, not necessarily the previous calendar workout.

Previous-occurrence rule:

- Same owner (`telegram_user_id`).
- Same exercise name after `LOWER(TRIM(...))` normalization.
- Different workout from the current one.
- Chronologically earlier:
  - `performed_at < current_performed_at`, or
  - same `performed_at` and `workout.id < current_workout_id`.
- Ordered by `performed_at DESC, id DESC`, limit 1.

Best-set comparison:

- A weighted set always ranks above a bodyweight set.
- Weighted sets: higher weight wins; repetitions break ties.
- Bodyweight sets: more repetitions wins.

Trend values:

| Trend | Meaning |
|---|---|
| `FIRST` | No previous occurrence |
| `IMPROVED` | Current best set ranks above previous best |
| `UNCHANGED` | Current best set equals previous best |
| `REGRESSED` | Current best set ranks below previous best |

If an exercise has no history, the bot says there are no previous records. If the number of sets differs, the comparison also reports `Sets: current vs previous`.

### 1.4 Workout history

Command:

```text
/training
```

Shows the 10 most recent workouts, newest first:

```text
Recent workouts:

• 03.09.2026 — Bench press, Pull-ups
• 01.09.2026 — Squats, Leg press
```

Each workout is selectable through a Telegram inline button. Selecting one opens the full workout.

### 1.5 Viewing a workout

A selected workout is displayed with:

- date;
- exercises;
- sets;
- optional comment;
- `Edit` and `Delete` inline buttons.

### 1.6 Exercise history

Command:

```text
/exercise Bench press
```

Shows all recorded executions of that exercise, newest first. The match is a case-insensitive substring match, so `/exercise bench` also finds `Bench press`.

This data is suitable for future charts and analytics.

### 1.7 Editing

A whole workout is edited at once.

Flow:

1. Open a workout.
2. Press `Edit`.
3. The bot asks for the corrected workout in the normal format.
4. The user sends the full workout.
5. The existing workout is replaced.
6. The original workout date is preserved unless the new message contains a date line.
7. The comparison is recalculated.

Additional rules:

- An edit session is keyed by `(chatId, telegramUserId)`.
- It expires 30 minutes after it was started (the timestamp is not refreshed on access).
- It is cleared by any command and after a successful edit.
- It is stored in memory only and is lost on restart.

### 1.8 Deletion

A workout can be deleted from its viewing screen.

Deletion requires confirmation:

```text
Delete workout from 03.09.2026?

[Yes, delete] [Cancel]
```

Deleting a workout also deletes its exercises and sets. Foreign keys use `ON DELETE CASCADE`, and the service also deletes rows explicitly.

If the workout no longer exists, the bot replies that it may have been deleted.

### 1.9 Comments

Comments are optional and belong to the whole workout.

Format:

```text
# Last set was very difficult
```

Multiple `#` lines are joined with newlines. The `#` syntax keeps the main workout format simple.

### 1.10 Dates and time zone

- `gym.time-zone` controls the `Clock` used for "now". Default: `UTC`.
- A date line is stored at `00:00` of that date.
- Without a date line, the current date/time from the configured clock is stored.
- Editing without a date line preserves the original `performed_at` value.
- Editing with a date line replaces it with `00:00` of the new date.
- Comparison ordering uses `performed_at` with `id` as a stable tie-breaker.
- There is no time-of-day input in the text format.

### 1.11 Commands

| Command | Handled by | Description |
|---|---|---|
| `/start` | `TelegramUpdateHandler` | Show help |
| `/help` | `TelegramUpdateHandler` | Show help |
| `/training` | `TrainingCommandHandler` | Recent workouts |
| `/exercise <name>` | `ExerciseCommandHandler` | Exercise history |
| `/cancel` | `TelegramUpdateHandler` | Cancel a pending edit |

Unknown commands receive an "Unknown command" message followed by help text. Commands may be sent as `/command@BotName`; the suffix is stripped.

---

## 2. Telegram bot scenarios

### Scenario A — new workout

The user sends a complete workout.

The bot:

1. Parses the message.
2. Validates it.
3. Saves the workout.
4. Finds previous records for each exercise.
5. Builds a comparison.
6. Sends the saved workout and comparison.

### Scenario B — first exercise occurrence

If an exercise has never been recorded:

```text
Workout saved.

Front squat
60 x 10
60 x 10
60 x 8

No previous records for this exercise.
```

### Scenario C — view recent workouts

The user sends `/training`. The bot shows recent workouts as selectable buttons. Selecting one opens the complete workout with `Edit` and `Delete` actions.

### Scenario D — exercise history

The user sends `/exercise Bench press`. The bot returns the history of that exercise, newest first.

### Scenario E — edit workout

The user opens a workout, presses `Edit`, and sends the complete corrected workout. The bot replaces the old version and recalculates the comparison. The original date is preserved unless the new message contains a date line.

### Scenario F — delete workout

The user opens a workout, presses `Delete`, confirms, and the workout is removed together with its exercises and sets.

### Scenario G — invalid input

If a set cannot be parsed, the bot reports the exact invalid line and expected format:

```text
Could not parse set:

80 kg

Expected:
weight x repetitions

Example:
80 x 10
```

Nothing is saved until the complete message is valid.

### Scenario H — backdated workout

The user supplies a date in the past. The workout is inserted with that date. Its comparison uses only chronologically earlier workouts, so adding a backdated workout does not change comparisons for later workouts that were already saved.

### Scenario I — unauthorized user

An update from a Telegram user outside the allowlist is ignored. No data is returned and no error is shown.

### Scenario J — expired edit session

If the user waits more than 30 minutes after pressing `Edit`, the next text message is treated as a new workout rather than an edit. `/cancel` clears the session explicitly.

### Scenario K — restart

After a restart, the SQLite database retains all workouts, exercises, and sets. Pending edit sessions are lost. Database migrations complete before the bot session starts polling.

---

## 3. Architecture

### 3.1 Technology stack

- Java 17
- Spring Boot 4.1.1
- Maven
- SQLite (`org.xerial:sqlite-jdbc`)
- Spring Data JDBC
- Telegram Bots API 8.3.0 (long polling)
- JUnit 5
- Mockito
- Lombok

Spring Data JDBC is preferred over JPA/Hibernate because the data model is simple and does not require lazy loading, entity lifecycle management, proxies, or complex ORM behavior.

### 3.2 Application architecture

```text
Telegram
    |
    v
+-----------------------+
| Telegram layer        |
| update handler        |
| command handlers      |
| formatters            |
+-----------+-----------+
            |
            v
+-----------------------+
| Application layer     |
| WorkoutService        |
| WorkoutComparison     |
+-----------+-----------+
            |
            v
+-----------------------+
| Domain                |
| Workout               |
| Exercise              |
| WorkoutSet            |
+-----------+-----------+
            |
            v
+-----------------------+
| Persistence           |
| repositories          |
| SQLite                |
+-----------------------+
```

The parser is a separate component:

```text
Telegram message
       |
       v
 WorkoutParser
       |
       v
 Validation
       |
       v
 WorkoutService
```

The parser must not know about Telegram, SQLite, or Spring services.

The comparison service must not know how Telegram messages are sent.

### 3.3 Telegram transport

- The bot uses **long polling**, not webhooks.
- No inbound port is required.
- `TelegramGateway` abstracts message sending so the update handler is unit-testable.
- `TelegramGatewayImpl` wraps `OkHttpTelegramClient`.
- Long texts are split by `TextChunker` at 4000 characters (Telegram's limit is 4096).
- When a keyboard is attached, it is attached to the last chunk.

### 3.4 Startup and configuration

- `TelegramProperties` binds `telegram.*`.
- `GymProperties` binds `gym.*`.
- `TelegramConfigValidator` validates the allowlist in `@PostConstruct`.
- `TelegramBotConfig` creates the Telegram client, gateway, update handler, bot, long-polling application, and bot session.
- If the bot token is blank, `TelegramBotConfig.telegramClient()` throws at startup. Tests provide a mock `TelegramClient`.
- `DatabaseMigrationRunner` runs in `@PostConstruct`, is annotated with `@DependsOnDatabaseInitialization`, and the bot session depends on it, so migrations complete before polling starts.

### 3.5 Error handling

- Parse errors are user-facing and include the offending line.
- `WorkoutNotFoundException` produces a safe "not found or deleted" message.
- Unexpected exceptions are logged and the user receives "Something went wrong. Please try again."
- Telegram API failures are wrapped in `TelegramMessagingException`.
- Startup fails fast for a missing token, invalid allowlist, or failed migration.

---

## 4. Maven project structure

```text
GymJournalBot/
├── pom.xml
├── mvnw
├── mvnw.cmd
├── README.md
├── spec.md
├── DOCUMENTATION.md
├── IMPLEMENTATION_REPORT.md
└── src/
    ├── main/
    │   ├── java/
    │   │   └── com/example/gymtracker/
    │   │       ├── GymTrackerApplication.java
    │   │       ├── common/
    │   │       ├── comparison/
    │   │       ├── config/
    │   │       ├── parser/
    │   │       ├── telegram/
    │   │       └── workout/
    │   └── resources/
    │       ├── application.yml
    │       └── schema.sql
    └── test/
        └── java/
            └── com/example/gymtracker/
                ├── GymTrackerApplicationTests.java
                ├── common/
                ├── comparison/
                ├── parser/
                ├── telegram/
                └── workout/
```

---

## 5. Database structure

Three main tables:

```text
workout
   |
   +-- workout_exercise
             |
             +-- workout_set
```

### 5.1 workout

One row = one workout.

```text
workout
-------------------------
id                INTEGER PK
telegram_user_id  INTEGER NOT NULL
performed_at      DATETIME NOT NULL
comment           TEXT NULL
created_at        DATETIME NOT NULL
updated_at        DATETIME NOT NULL
```

- `telegram_user_id` — owner of the workout.
- `performed_at` — date/time of the workout.
- `created_at` — when the record was created.
- `updated_at` — when it was last edited.
- `comment` — optional workout comment.

### 5.2 workout_exercise

One row = one exercise inside a workout.

```text
workout_exercise
-------------------------
id          INTEGER PK
workout_id  INTEGER FK -> workout(id) ON DELETE CASCADE
name        TEXT NOT NULL
position    INTEGER NOT NULL
```

`position` preserves the order in which exercises were entered.

### 5.3 workout_set

One row = one set.

```text
workout_set
-------------------------
id           INTEGER PK
exercise_id  INTEGER FK -> workout_exercise(id) ON DELETE CASCADE
position     INTEGER NOT NULL
weight       DECIMAL(10,2) NULL
bodyweight   BOOLEAN NOT NULL DEFAULT 0
repetitions  INTEGER NOT NULL
```

For `80 x 10`:

```text
weight = 80
bodyweight = false
repetitions = 10
```

For `bw x 10`:

```text
weight = NULL
bodyweight = true
repetitions = 10
```

`bw` is a user-input representation, not a separate weight type.

### 5.4 Indexes and constraints

- `idx_workout_user_performed_at` on `workout (telegram_user_id, performed_at, id)`
- `idx_exercise_workout` on `workout_exercise (workout_id)`
- `idx_set_exercise` on `workout_set (exercise_id)`
- `idx_exercise_name` on `workout_exercise (name)`
- Foreign keys use `ON DELETE CASCADE`.
- `PRAGMA foreign_keys = ON` is set through Hikari's `connection-init-sql` for every connection.

### 5.5 SQLite specifics

- SQLite stores booleans as integers. `DatabaseConfig` registers `IntegerToBooleanConverter` and `BooleanToIntegerConverter`.
- Spring Data JDBC has no native SQLite dialect. `DatabaseConfig` provides `SQLiteDialect`, which extends `JdbcH2Dialect` for SQL rendering, pagination, and generated-key behavior.
- `sqlite-jdbc` returns `DATETIME` values as `String` from plain `getObject()`. The comparison service therefore uses a Spring Data JDBC projection (`PreviousExerciseOccurrence`) instead of raw `JdbcTemplate` row maps, so the framework performs the `LocalDateTime` conversion.

### 5.6 Migrations

`DatabaseMigrationRunner` uses `PRAGMA user_version`.

Current version: `1`.

Migration V1:

1. Check whether `workout.telegram_user_id` exists.
2. If missing, add it as a nullable column.
3. Backfill all legacy rows with the first configured allowed user ID.
4. Verify no `NULL` values remain.
5. Create `idx_workout_user_performed_at` if missing.
6. Set `PRAGMA user_version = 1`.

The migration is idempotent for the column and index checks.

### 5.7 Schema initialization

`src/main/resources/schema.sql` uses only idempotent statements:

```sql
CREATE TABLE IF NOT EXISTS ...;
CREATE INDEX IF NOT EXISTS ...;
```

It never drops existing tables. `application.yml` keeps `spring.sql.init.mode: always`, which is safe because the script is idempotent. The owner/date index is intentionally created by `DatabaseMigrationRunner`, not by `schema.sql`, because a legacy database may not yet have the `telegram_user_id` column when schema initialization runs.

### 5.8 Backup and restore

Back up the SQLite file while the service is stopped, or use SQLite's online backup command:

```bash
sqlite3 gym-tracker.db ".backup 'gym-tracker-backup.db'"
sqlite3 gym-tracker-backup.db "PRAGMA integrity_check;"
```

Restore by stopping the service, replacing the database file, and starting the service again.

---

## 6. Classes and packages

### 6.1 Package tree

```text
com.example.gymtracker
│
├── GymTrackerApplication.java
│
├── common/
│   └── TextChunker.java
│
├── comparison/
│   ├── BestSetTrend.java
│   ├── ComparisonResult.java
│   ├── ExerciseComparison.java
│   ├── PreviousExerciseOccurrence.java
│   └── WorkoutComparisonService.java
│
├── config/
│   ├── DatabaseConfig.java
│   ├── DatabaseMigrationRunner.java
│   ├── GymProperties.java
│   ├── TelegramAccessService.java
│   ├── TelegramBotConfig.java
│   ├── TelegramConfigValidator.java
│   └── TelegramProperties.java
│
├── parser/
│   ├── ParsedExercise.java
│   ├── ParsedSet.java
│   ├── ParsedWorkout.java
│   ├── WorkoutParseException.java
│   └── WorkoutParser.java
│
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
│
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
```

### 6.2 Responsibilities

#### `GymTrackerBot`

Implements `LongPollingSingleThreadUpdateConsumer`. Receives updates and delegates to `TelegramUpdateHandler`.

#### `TelegramUpdateHandler`

Determines whether an update is:

- ordinary text;
- a command;
- an inline-button callback.

Checks the allowlist, ignores group chats, routes to command handlers, and owns the open/edit/delete callback flows.

#### Command handlers

- `TrainingCommandHandler` — `/training`
- `ExerciseCommandHandler` — `/exercise <name>`

#### `WorkoutParser`

Converts raw workout text into a `ParsedWorkout`. It is independent of Telegram, SQLite, and Spring services (the `@Component` annotation only enables dependency injection).

#### `WorkoutService`

Contains workout business operations:

- create;
- get by ID (owner-scoped);
- list recent;
- get exercise history;
- update;
- delete.

#### `WorkoutComparisonService`

Finds the previous occurrence of each exercise and produces comparison data.

#### Formatters

- `WorkoutFormatter` — workout and exercise history text
- `ComparisonFormatter` — saved/edited workout plus comparison text

#### Repositories

Hide database access from business logic. All queries that return user data include a `telegram_user_id` filter.

### 6.3 Unused/dead code

- `TelegramProperties.isBotEnabled()` and `TelegramAccessService.size()` are not used in production code.

The previously unused raw-SQL comparison query and its `ExerciseWithPerformedAt` projection/converter were removed during the audit fixes.

---

## 7. Implementation status

| Stage | Status | Notes |
|---|---|---|
| 1. Project bootstrap | Done | Maven, Java 17, Spring Boot 4.1.1, SQLite, Telegram Bots 8.3.0 |
| 2. Database | Done | Three tables, FKs, indexes; idempotent `schema.sql` |
| 3. Domain model | Done | `Workout`, `Exercise`, `WorkoutSet` |
| 4. Parser | Done | Dates, comments, `bw`, decimals, validation errors |
| 5. Persistence/service | Done | Owner-scoped CRUD, history |
| 6. Telegram input | Done | Long polling, commands, error handling |
| 7. Comparison | Done | Repository projection avoids the SQLite timestamp cast bug |
| 8. History | Done | `/training`, `/exercise`, inline navigation |
| 9. Editing/deletion | Done | 30-minute in-memory edit sessions, delete confirmation |
| 10. Polish | Done | Logging, chunking, validation, green test suite |
| Extra: multi-user | Done | Exactly two allowlisted IDs, owner isolation |
| Extra: explicit dates | Done | `Дата:` / `Date:` lines |
| Extra: migration | Done | `PRAGMA user_version` V1 |

---

## 8. Testing

Testing is focused on business-critical parts rather than trivial getters and setters.

### 8.1 Parser tests — highest priority

Valid inputs:

```text
Bench press
80 x 10
80 x 8
75 x 10
```

```text
Bench press:
80x10, 80x8, 75x10
```

```text
Yates row: 40x12, 50x12, 60x12
```

```text
Pull-ups
bw x 10
bw x 8
```

```text
Bench press
80.5 x 10
80.5 x 8
```

```text
Bench press
80 x 10

Pull-ups
bw x 10
```

Comments:

```text
Bench press
80 x 10

# Good workout
```

Dates:

```text
Дата: 25.11.2026
Bench press
80 x 10
```

Invalid input:

- missing repetitions;
- missing weight;
- malformed separator;
- non-numeric weight;
- non-numeric repetitions;
- empty exercise;
- set before an exercise;
- malformed `bw`;
- invalid date;
- multiple date lines;
- date after the first exercise (current behavior: treated as an exercise name).

### 8.2 Comparison tests

Verify:

- previous exercise is found correctly;
- comparison uses the previous occurrence of that exercise;
- no history produces `FIRST`;
- heavier best set is detected;
- unchanged result is handled;
- lower weight is handled;
- different number of sets is handled;
- `bw` exercises are compared correctly;
- backdated workouts are compared chronologically;
- same-date workouts use `id` as a tie-breaker;
- user isolation is respected.

### 8.3 Service tests

Test:

- saving a workout;
- retrieving it;
- listing recent workouts;
- retrieving exercise history;
- editing with and without a date;
- deleting;
- owner scoping.

Mock repositories where appropriate.

### 8.4 Repository/integration tests

Use a test SQLite database to verify:

- schema;
- foreign keys;
- workout -> exercises -> sets persistence;
- update behavior;
- cascade deletion;
- multi-user isolation;
- backdated comparison.

### 8.5 Telegram handler tests

Verify that:

- ordinary text is passed to the parser;
- `/training` invokes history logic;
- `/exercise` invokes exercise history;
- edit callbacks start the edit flow;
- delete requires confirmation;
- parser errors are returned to the user;
- unauthorized users are ignored;
- group chats are ignored.

Telegram API itself does not need to be tested against the real service in unit tests.

### 8.6 Current test suite

Eight test classes, 94 tests total:

| Class | Tests |
|---|---|
| `TextChunkerTest` | 4 |
| `ExerciseComparisonTest` | 11 |
| `WorkoutComparisonServiceTest` | 5 |
| `GymTrackerApplicationTests` | 1 |
| `WorkoutParserTest` | 36 |
| `TelegramUpdateHandlerTest` | 12 |
| `WorkoutServiceTest` | 9 |
| `WorkoutPersistenceIntegrationTest` | 10 |

**Current result:** `Tests run: 94, Failures: 0, Errors: 0, Skipped: 0`. `./mvnw clean package` succeeds.

### 8.7 Test gaps

- Dedicated tests for `TelegramConfigValidator` (empty, duplicate, non-positive IDs).
- A test that verifies data survives an application restart.
- End-to-end manual smoke test against a real bot token.
- Deployment smoke test (systemd, permissions, backup/restore).

### 8.8 Manual end-to-end smoke test

Before considering the MVP complete, verify manually:

```text
send workout
      ↓
parse
      ↓
validate
      ↓
save SQLite
      ↓
find previous workout
      ↓
show comparison
      ↓
/training
      ↓
open workout
      ↓
edit
      ↓
open again
      ↓
delete
```

Also verify:

- restart the process and confirm the workout still exists;
- send a workout from the second allowed account and confirm isolation;
- send from an unauthorized account and confirm silence;
- send a backdated workout and confirm comparison ordering;
- wait for an edit session to expire and confirm the next text is treated as a new workout.

---

## 9. Deployment and operations

### 9.1 Environment configuration

| Variable | Required | Default | Description |
|---|---|---|---|
| `TELEGRAM_BOT_TOKEN` | Yes | empty | Bot token |
| `TELEGRAM_BOT_USERNAME` | No | empty | Unused by long polling |
| `TELEGRAM_ALLOWED_USER_IDS` | Yes | none | Exactly two unique positive user IDs |
| `GYM_DATABASE_URL` | No | `jdbc:sqlite:gym-tracker.db` | SQLite JDBC URL |
| `GYM_TIME_ZONE` | No | `UTC` | Time zone for "today" |

### 9.2 Build

```bash
./mvnw clean test
./mvnw clean package
java -jar target/GymJournalBot-0.0.1-SNAPSHOT.jar
```

### 9.3 systemd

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

No inbound port is required.

### 9.4 Database path and permissions

- Use an absolute path, for example `jdbc:sqlite:/opt/gymjournal/data/gym-tracker.db`.
- Ensure the parent directory exists and is writable by the service user.
- SQLite creates the file but not missing parent directories.

### 9.5 Backups

- Stop the service before a plain file copy, or use `sqlite3 .backup`.
- Verify with `PRAGMA integrity_check`.
- Test a restore before relying on the bot.
- Schedule backups with cron or a systemd timer.

### 9.6 Logging and monitoring

- Application logs go to stdout; systemd captures them in the journal.
- `journalctl -u gymjournal -f` for live logs.
- No actuator/health endpoint is configured. Consider adding one or a simple process watchdog.

### 9.7 Security

- Keep the bot token in an environment file with `600` permissions, never in VCS.
- `application.yml` contains no default allowlist; `TELEGRAM_ALLOWED_USER_IDS` must be set explicitly.
- Keep the allowlist restricted to the intended accounts.
- Owner scoping prevents cross-user access even if IDs are guessed.
- Unauthorized users receive no response.

### 9.8 Pre-deployment checklist

The critical audit findings are fixed:

- [x] `schema.sql` is idempotent; restarts no longer delete data.
- [x] Previous-exercise lookup uses a Spring Data JDBC projection, avoiding the SQLite `DATETIME` cast bug.
- [x] Test suite is green (94 tests, 0 failures, 0 errors).
- [x] Hard-coded allowed user IDs removed from `application.yml`.
- [x] Migrations run before the bot session starts polling.
- [x] No-op timezone conversion removed from the update handler.
- [x] Unused comparison projection/converter and repository methods removed.

Before starting the service on the VPS, verify:

- [ ] `TELEGRAM_BOT_TOKEN` is set and kept out of version control.
- [ ] `TELEGRAM_ALLOWED_USER_IDS` contains exactly two unique positive IDs.
- [ ] `GYM_DATABASE_URL` is an absolute path in an existing, writable directory.
- [ ] `GYM_TIME_ZONE` matches the intended locale for "today".
- [ ] A backup/restore procedure is configured and tested.
- [ ] Logs are visible via `journalctl -u gymjournal -f`.
- [ ] The jar was built with `./mvnw clean package` (tests included).
- [ ] After the first start, send a workout, restart the service, and confirm the workout still exists.

Remaining known limitations are documented in the project `README.md`; none block deployment.

---

## 10. Future extensions

The initial architecture intentionally leaves room for:

- progress charts;
- personal records (PR);
- estimated 1RM;
- training volume;
- exercise progression analysis;
- more detailed statistics;
- arbitrary user counts with per-user settings;
- WAL mode and connection tuning for higher write concurrency;
- Flyway/Liquibase migrations instead of the custom runner;
- health checks and metrics.

These should be added later without changing the basic input format.

The MVP remains centered around one principle:

> **Send a workout in a simple text format -> it is saved automatically -> the bot immediately shows how it compares with the previous performance.**

---

## 11. Glossary

| Term | Meaning |
|---|---|
| Set | One `weight x repetitions` entry |
| Exercise | A named block of sets inside a workout |
| Workout | A dated collection of exercises, owned by one Telegram user |
| `bw` | Bodyweight; stored as `bodyweight = true, weight = null` |
| Best set | Highest-ranked set by the comparison rules |
| Previous occurrence | The most recent earlier workout containing the same exercise for the same user |
| Allowlist | The fixed set of Telegram user IDs allowed to use the bot |
| Owner scoping | Filtering every query by `telegram_user_id` |
