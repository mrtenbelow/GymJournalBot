# GymJournalBot — Full Documentation

## Overview

GymJournalBot is a Telegram bot for tracking gym workouts. It lets users save workout sessions by sending plain text, browse past workouts, view exercise history, and compare performance across sessions. It supports exactly two Telegram users with fully isolated data.

**Tech stack:** Java 17, Spring Boot 4.1.1, Spring Data JDBC, SQLite, Telegram Bots API 8.3.0, JUnit 5 + Mockito

**Test coverage:** 94 tests, all passing

---

## Features

### 1. Save workouts by sending text

Send a workout as plain text and it's saved automatically:

```
Bench press:
80x10, 80x8

Pull-ups:
bw x 10

Yates row: 40x12, 50x12, 60x12
```

Format: exercise name (trailing colon optional), then comma-separated sets as `weight x reps`. Sets can be on the same line or on separate lines. Use `bw` for bodyweight exercises.

### 2. Specify a workout date

Add a date line at the top to set the workout date:

```
Дата: 25.11.2026

Bench press:
80x10, 80x8
```

Or use English: `Date: 25.11.2026`. The date must be before the first exercise.

If no date is specified, today's date (based on the server's configured timezone) is used.

### 3. Multi-user isolation

Two Telegram accounts can use the bot. Each sees only their own workouts. No cross-user access is possible.

### 4. Browse recent workouts

`/training` shows your recent workouts as buttons. Tap any to open, edit, or delete.

### 5. Exercise history

`/exercise Bench press` shows all past sessions where you did bench press, newest first.

### 6. Compare with past performance

After saving, the bot shows how your sets compare to your previous best on each exercise — with trend arrows (up/down/same).

### 7. Edit workouts

Tap "Edit" on any workout, send corrected text, and it replaces the old one. The original date is preserved unless you specify a new one.

### 8. Delete workouts

Tap "Delete" and confirm with "Yes, delete".

### 9. Comments

Add `#` lines anywhere in your workout text for notes:

```
Bench press:
80x10

# Felt strong today
```

---

## Configuration

Set these environment variables:

```bash
TELEGRAM_BOT_TOKEN=<your-bot-token>
TELEGRAM_BOT_USERNAME=<your-bot-username>
TELEGRAM_ALLOWED_USER_IDS=111111111,222222222
GYM_DATABASE_URL=jdbc:sqlite:/opt/gymjournal/data/gym-tracker.db
GYM_TIME_ZONE=Europe/Moscow
```

**Important:** `TELEGRAM_ALLOWED_USER_IDS` must contain exactly two unique positive integers. Empty, missing, duplicate, or non-positive values cause the bot to refuse to start.

---

## Architecture

```
Telegram Update
    |
    v
TelegramUpdateHandler          ← routes updates, checks allowlist
    |
    +--> TelegramAccessService ← verifies sender is in allowed list
    |
    +--> WorkoutParser         ← parses text into structured data
    |
    +--> WorkoutService        ← business logic, owner-scoped
    |       |
    |       +--> WorkoutRepository   ← saves/loads workouts
    |       +--> ExerciseRepository  ← saves/loads exercises
    |       +--> WorkoutSetRepository ← saves/loads sets
    |
    +--> WorkoutComparisonService ← finds previous occurrences for comparison
    |
    +--> Formatters            ← converts data to Telegram message text
    |
    +--> TelegramGateway       ← sends messages (with chunking for long texts)
```

### Package structure

```
com.example.gymtracker
├── GymTrackerApplication.java          ← entry point
├── common/
│   └── TextChunker.java                ← splits long messages for Telegram
├── comparison/
│   ├── BestSetTrend.java               ← IMPROVED, REGRESSED, SAME, FIRST
│   ├── ComparisonResult.java           ← workout + per-exercise comparisons
│   ├── ExerciseComparison.java         ← one exercise's comparison data
│   └── WorkoutComparisonService.java   ← finds previous exercise occurrences
├── config/
│   ├── DatabaseConfig.java             ← Clock, dialect, converters
│   ├── DatabaseMigrationRunner.java    ← versioned DB migrations
│   ├── GymProperties.java              ← gym.time-zone setting
│   ├── TelegramAccessService.java      ← allowlist checker
│   ├── TelegramBotConfig.java          ← Telegram bean wiring
│   ├── TelegramConfigValidator.java    ← startup validation
│   └── TelegramProperties.java         ← bot token + allowed user IDs
├── parser/
│   ├── ParsedExercise.java             ← exercise name + sets
│   ├── ParsedSet.java                  ← weight/bodyweight + reps
│   ├── ParsedWorkout.java              ← date + comment + exercises
│   ├── WorkoutParseException.java      ← parsing error with raw line
│   └── WorkoutParser.java              ← text → ParsedWorkout
├── telegram/
│   ├── GymTrackerBot.java              ← Telegram bot wrapper
│   ├── InlineButton.java               ← inline keyboard button data
│   ├── TelegramGateway.java            ← message sending abstraction
│   ├── TelegramGatewayImpl.java        ← actual Telegram API calls
│   ├── TelegramMessagingException.java ← wrapper for Telegram errors
│   ├── TelegramUpdateHandler.java      ← routes updates to handlers
│   ├── EditSessionStore.java           ← tracks pending edit sessions
│   ├── command/
│   │   ├── CommandHandler.java         ← interface for command handlers
│   │   ├── ExerciseCommandHandler.java ← /exercise <name>
│   │   └── TrainingCommandHandler.java ← /training
│   └── formatter/
│       ├── ComparisonFormatter.java    ← comparison → message text
│       └── WorkoutFormatter.java       ← workout → message text
└── workout/
    ├── application/
    │   ├── WorkoutNotFoundException.java
    │   └── WorkoutService.java         ← CRUD + owner scoping
    ├── domain/
    │   ├── Exercise.java               ← exercise in a workout
    │   ├── ExerciseHistoryEntry.java   ← one exercise occurrence in history
    │   ├── Workout.java                ← workout entity (with telegramUserId)
    │   ├── WorkoutDetails.java         ← workout + exercises + sets
    │   ├── WorkoutSet.java             ← one set (weight, bodyweight, reps)
    │   └── WorkoutSummary.java         ← short workout entry for lists
    └── persistence/
        ├── ExerciseRepository.java     ← exercise queries with owner filter
        ├── WorkoutRepository.java      ← workout queries with owner filter
        └── WorkoutSetRepository.java   ← set queries with owner filter
```

---

## Database

### Schema

One SQLite database with three tables:

**workout**
| Column | Type | Notes |
|--------|------|-------|
| id | INTEGER | Primary key |
| telegram_user_id | INTEGER | Owner (NOT NULL) |
| performed_at | DATETIME | Workout date/time |
| comment | TEXT | Optional notes |
| created_at | DATETIME | Record creation time |
| updated_at | DATETIME | Last update time |

**workout_exercise**
| Column | Type | Notes |
|--------|------|-------|
| id | INTEGER | Primary key |
| workout_id | INTEGER | FK → workout |
| name | TEXT | Exercise name |
| position | INTEGER | Display order |

**workout_set**
| Column | Type | Notes |
|--------|------|-------|
| id | INTEGER | Primary key |
| exercise_id | INTEGER | FK → workout_exercise |
| position | INTEGER | Display order |
| weight | DECIMAL | null if bodyweight |
| bodyweight | BOOLEAN | 1 if bodyweight |
| repetitions | INTEGER | Reps count |

Indexes:
- `idx_workout_user_performed_at` on `(telegram_user_id, performed_at DESC, id DESC)` — fast recent workout lookup
- `idx_exercise_workout` on `workout_exercise(workout_id)` — exercise lookup
- `idx_set_exercise` on `workout_set(exercise_id)` — set lookup
- `idx_exercise_name` on `workout_exercise(name)` — exercise history search

Foreign keys cascade deletes: removing a workout removes its exercises and sets automatically.

### Migration

The `DatabaseMigrationRunner` uses `PRAGMA user_version` to track schema version. On first run it:

1. Checks if `telegram_user_id` column exists
2. If not, adds it and backfills all existing rows with the first configured Telegram user ID
3. Creates the owner/date index
4. Sets version to 1

Running it twice is safe — it detects the column already exists and skips.

---

## Access Control

The bot uses a strict allowlist:

1. **Startup validation** (`TelegramConfigValidator`): On startup, checks that exactly two positive, unique user IDs are configured. Fails fast with a clear error if not.

2. **Per-update check** (`TelegramAccessService`): Every incoming message or button tap is checked against the allowlist using the sender's numeric Telegram ID (from `message.getFrom().getId()` or `callbackQuery.getFrom().getId()`).

3. **Owner scoping** (`WorkoutService`): Every database query filters by `telegram_user_id`. A user cannot see, edit, or delete another user's workouts even if they guess an ID.

Unauthorized users receive no response — the bot silently ignores their messages.

---

## Date Handling

- **Without date**: Uses the current date from the server's configured timezone (`GYM_TIME_ZONE`, defaults to UTC)
- **With date**: `Дата: dd.MM.yyyy` or `Date: dd.MM.yyyy` — strict format, validated on parse
- **Edit without date**: Preserves the original workout date
- **Edit with date**: Updates to the new date
- **Comparison**: Uses chronological ordering — `performed_at DESC, id DESC` — so backdated workouts are compared against truly earlier workouts, not later ones

---

## Error Handling

- **Parse errors**: User gets a clear message with the expected format
- **Not found**: Returns same message for "workout doesn't exist" and "workout belongs to another user" — no information leakage
- **Telegram errors**: Wrapped in `TelegramMessagingException`, logged with context but not shown to users
- **Startup failures**: Clear error messages for missing token, invalid allowlist, or failed migrations

---

## Testing

94 tests across 8 test classes:

| Class | Tests | What it covers |
|-------|-------|----------------|
| `TextChunkerTest` | 4 | Message splitting for long texts |
| `ExerciseComparisonTest` | 11 | Best set trend detection (improved/regressed/same/first) |
| `WorkoutComparisonServiceTest` | 5 | Previous exercise lookup with owner filtering |
| `GymTrackerApplicationTests` | 1 | Spring context loads, migration runs |
| `WorkoutParserTest` | 36 | All valid/invalid input formats, date parsing, comments |
| `TelegramUpdateHandlerTest` | 12 | Message routing, callbacks, allowlist, edit flow |
| `WorkoutServiceTest` | 9 | CRUD operations, date handling, owner scoping |
| `WorkoutPersistenceIntegrationTest` | 10 | Real SQLite: schema, FK cascade, multi-user isolation |

---

## Deployment

### Local development

```bash
./mvnw clean test          # run tests
./mvnw spring-boot:run     # start bot (needs TELEGRAM_BOT_TOKEN)
```

### Production (VPS)

1. Stop the current process
2. Backup database: `cp gym-tracker.db gym-tracker.db.backup-$(date +%Y%m%d-%H%M%S)`
3. Verify backup: `sqlite3 gym-tracker.db.backup-* "PRAGMA integrity_check;"`
4. Deploy new JAR
5. Set environment variables (token, allowed IDs, timezone, database URL)
6. Start the application
7. Check logs for migration success and allowlist validation
8. Test with both accounts, verify third account is blocked

---

## Limitations

1. **Weight vs bodyweight comparison**: Any weighted set is treated as stronger than any bodyweight set. Pull-ups transition (`bw x 10` → `10 x 5`) may not reflect genuine improvement.
2. **In-memory edit sessions**: Edit sessions are stored in memory only — lost on restart.
3. **N+1 queries**: Recent workouts and exercise history still load related data in separate queries. Acceptable for small datasets.
4. **SQLite dialect**: Custom dialect extends H2 dialect as a workaround, not a native SQLite implementation.
5. **Two users only**: The validator requires exactly two configured IDs. Not designed for arbitrary user counts.
