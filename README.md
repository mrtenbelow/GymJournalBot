# GymJournalBot

A Telegram bot for tracking gym workouts. Users send workouts in a simple text format, and the bot saves them automatically and shows a comparison with previous performance.

## Features

- Log workouts via plain text (exercises, sets, weight x reps)
- Automatic comparison with previous exercise history
- Workout history browser (`/training`)
- Exercise-specific history (`/exercise <name>`)
- Edit and delete workouts
- Optional workout comments

## Tech Stack

| Technology | Purpose |
|---|---|
| Java 17 | Language |
| Spring Boot 4.1.1 | Application framework |
| Spring Data JDBC | Data access |
| SQLite | Database |
| Telegram Bots API 8.3.0 | Bot integration |
| Lombok | Boilerplate reduction |
| Maven | Build tool |

## Project Structure

```
src/main/java/com/example/gymtracker/
├── GymTrackerApplication.java      # Application entry point
├── comparison/
│   ├── BestSetTrend.java           # Enum for trend direction (up/down/same)
│   ├── ComparisonResult.java       # DTO holding comparison result
│   ├── ExerciseComparison.java     # Single exercise comparison logic
│   └── WorkoutComparisonService.java # Orchestrates comparison for a workout
├── config/
│   ├── DatabaseConfig.java         # Database configuration
│   ├── TelegramBotConfig.java      # Telegram bot bean setup
│   └── TelegramProperties.java     # Bot token & username properties
├── parser/
│   ├── ParsedExercise.java         # Parsed exercise DTO
│   ├── ParsedSet.java              # Parsed set DTO
│   ├── ParsedWorkout.java          # Parsed workout DTO
│   ├── WorkoutParseException.java  # Parse error type
│   └── WorkoutParser.java          # Text → ParsedWorkout parser
├── telegram/
│   ├── command/
│   │   ├── CancelCommand.java      # /cancel handler
│   │   ├── Command.java            # Command interface
│   │   ├── ExerciseCommand.java    # /exercise handler
│   │   ├── StartCommand.java       # /start handler
│   │   └── TrainingCommand.java    # /training handler
│   ├── formatter/
│   │   ├── MessageFormatter.java   # Telegram message builder
│   │   └── WorkoutViewer.java      # Workout display formatter
│   ├── callback/
│   │   ├── CallbackData.java       # Inline button callback data
│   │   ├── CallbackHandler.java     # Callback handler interface
│   │   └── CallbackHandlerFactory.java # Factory for callback handlers
│   ├── edit/
│   │   └── EditSessionStore.java   # In-memory store for edit sessions
│   ├── handler/
│   │   └── TelegramUpdateHandler.java # Routes updates to commands/callbacks
│   └── GymTrackerBot.java          # Main Telegram bot class (LongPolling)
└── workout/
    ├── application/
    │   ├── WorkoutNotFoundException.java
    │   └── WorkoutService.java     # Workout CRUD + history service
    ├── domain/
    │   ├── Exercise.java           # Exercise entity
    │   ├── ExerciseHistoryEntry.java
    │   ├── Workout.java            # Workout aggregate root
    │   ├── WorkoutDetails.java
    │   ├── WorkoutSet.java         # WorkoutSet entity
    │   └── WorkoutSummary.java
    └── persistence/
        ├── ExerciseRepository.java
        ├── WorkoutRepository.java
        └── WorkoutSetRepository.java

src/main/resources/
├── application.yml                 # App config (DB, Telegram properties)
└── schema.sql                      # Database schema (workouts, exercises, sets)

src/test/java/com/example/gymtracker/
├── comparison/                     # Comparison logic tests
├── parser/                         # WorkoutParser tests
├── telegram/                       # TelegramUpdateHandler tests
└── workout/
    ├── application/                # WorkoutService tests
    └── persistence/                # Persistence integration tests
```
