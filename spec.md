# Telegram Gym Tracker Bot — Project Specification

## 1. Functional requirements

### 1.1 User
- Bot is designed for one user.
- No registration/authentication flow is required.
- Telegram `user_id` may be used as a whitelist check to prevent others from using the bot.

### 1.2 Adding a workout
A complete workout is sent as one ordinary text message.

Example:

```text
Bench press
80 x 10
80 x 8
75 x 10

Pull-ups
bw x 10
bw x 8
bw x 7

# Good workout
```

Rules:
- First line of an exercise block is the exercise name.
- Following lines are sets.
- Set format: `weight x repetitions`.
- Number of sets is unlimited.
- Empty lines separate exercises.
- `bw` means bodyweight.
- `BW`, `bw`, `Bw`, etc. should be treated equivalently.
- A line beginning with `#` is an optional workout comment.
- Workout date is assigned automatically from the message date.
- Invalid input must not result in a partially saved workout.

### 1.3 Automatic comparison
After receiving a valid workout:
1. Parse it.
2. Validate it.
3. Save it automatically — no "Save?" confirmation.
4. For every exercise, find its previous occurrence.
5. Show the current result and the previous result.

Comparison is against the previous execution of the same exercise, not necessarily the previous calendar workout.

If an exercise has no history, indicate that there are no previous records.

### 1.4 Workout history
Command:

```text
/training
```

Shows recent workouts, for example:

```text
03.09.2026
• Bench press
• Pull-ups

01.09.2026
• Squats
• Leg press
```

A workout can be selected through Telegram inline buttons.

### 1.5 Viewing a workout
Selected workout is displayed in full:
- date;
- exercises;
- sets;
- optional comment;
- actions for editing and deletion.

### 1.6 Exercise history
Command:

```text
/exercise Bench press
```

Shows all recorded executions of that exercise, newest first.

This data should later be suitable for charts and analytics.

### 1.7 Editing
A whole workout is edited at once.

Flow:
1. Select workout.
2. Press `Edit`.
3. Bot asks for the corrected workout in the normal format.
4. User sends the full workout.
5. Existing workout is replaced.
6. Original workout date is preserved.
7. Comparison is recalculated.

### 1.8 Deletion
A workout can be deleted from its viewing screen.

Deletion requires confirmation:

```text
Delete workout from 03.09.2026?

[Yes, delete] [Cancel]
```

Deleting a workout also deletes its exercises and sets.

### 1.9 Comments
Comments are optional and belong to the whole workout.

Format:

```text
# Last set was very difficult
```

The `#` syntax keeps the main workout format simple.

---

## 2. Telegram bot scenarios

### Scenario A — new workout
User sends a complete workout.

Bot:
1. Parses the message.
2. Validates it.
3. Saves the workout with the current date.
4. Finds previous records for each exercise.
5. Builds a comparison.
6. Sends the saved workout and comparison.

### Scenario B — first exercise occurrence
If an exercise has never been recorded:

```text
Workout saved.

Front squat
60 × 10
60 × 10
60 × 8

No previous records for this exercise.
```

### Scenario C — view recent workouts
User sends:

```text
/training
```

Bot shows recent workouts as selectable buttons.

Selecting one opens the complete workout with `Edit` and `Delete` actions.

### Scenario D — exercise history
User sends:

```text
/exercise Bench press
```

Bot returns the history of that exercise.

### Scenario E — edit workout
User selects a workout, presses `Edit`, and sends the complete corrected workout.

Bot replaces the old version while preserving the original workout date.

### Scenario F — delete workout
User selects a workout, presses `Delete`, confirms the action, and the workout is removed.

### Scenario G — invalid input
If a set cannot be parsed, the bot reports the exact invalid line and expected format.

Example:

```text
Could not parse set:

80 kg

Expected:
weight x repetitions

Example:
80 x 10
```

Nothing is saved until the complete message is valid.

---

# 3. Architecture — Java 17 / Spring Boot / Maven

## 3.1 Technology stack

- Java 17
- Spring Boot 3.x
- Maven
- SQLite
- Spring Data JDBC
- Telegram Bot API
- JUnit 5
- Mockito

Spring Data JDBC is preferred over JPA/Hibernate because the data model is simple and does not require lazy loading, entity lifecycle management, proxies, or complex ORM behavior.

## 3.2 Application architecture

```text
Telegram
    |
    v
+-----------------------+
| Telegram layer        |
| handlers / commands   |
+-----------+-----------+
            |
            v
+-----------------------+
| Application layer     |
| WorkoutService        |
| History               |
| Comparison            |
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
| Repositories          |
| SQLite                |
+-----------------------+
```

Parser is a separate component:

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

---

# 4. Maven project structure

```text
gym-tracker-bot/
├── pom.xml
└── src/
    ├── main/
    │   ├── java/
    │   │   └── com/example/gymtracker/
    │   │       ├── GymTrackerApplication.java
    │   │       ├── config/
    │   │       ├── telegram/
    │   │       ├── parser/
    │   │       ├── workout/
    │   │       ├── comparison/
    │   │       └── common/
    │   └── resources/
    │       ├── application.yml
    │       └── schema.sql
    └── test/
        └── java/
            └── com/example/gymtracker/
```

---

# 5. Database structure

Three main tables are sufficient:

```text
workout
   |
   +-- workout_exercise
             |
             +-- workout_set
```

## 5.1 workout

One row = one workout.

```text
workout
-------------------------
id              INTEGER PK
performed_at    DATETIME
comment         TEXT NULL
created_at      DATETIME
updated_at      DATETIME
```

- `performed_at` — date/time of the workout.
- `created_at` — when the record was created.
- `updated_at` — when it was last edited.
- `comment` — optional workout comment.

## 5.2 workout_exercise

One row = one exercise inside a workout.

```text
workout_exercise
-------------------------
id              INTEGER PK
workout_id      INTEGER FK
name            TEXT
position        INTEGER
```

`position` preserves the order in which exercises were entered.

## 5.3 workout_set

One row = one set.

```text
workout_set
-------------------------
id              INTEGER PK
exercise_id     INTEGER FK
position        INTEGER
weight          DECIMAL NULL
bodyweight      BOOLEAN
repetitions     INTEGER
```

No `WeightType` enum is needed.

For:

```text
80 x 10
```

store:

```text
weight = 80
bodyweight = false
repetitions = 10
```

For:

```text
bw x 10
```

store:

```text
weight = NULL
bodyweight = true
repetitions = 10
```

`bw` is therefore a user-input representation, not a `WeightType`.

---

# 6. Classes and packages

Recommended package structure:

```text
com.example.gymtracker
│
├── GymTrackerApplication.java
│
├── config/
│   ├── TelegramBotConfig.java
│   └── DatabaseConfig.java
│
├── telegram/
│   ├── GymTrackerBot.java
│   ├── TelegramUpdateHandler.java
│   │
│   ├── command/
│   │   ├── CommandHandler.java
│   │   ├── TrainingCommandHandler.java
│   │   └── ExerciseCommandHandler.java
│   │
│   └── formatter/
│       ├── WorkoutFormatter.java
│       └── ComparisonFormatter.java
│
├── parser/
│   ├── WorkoutParser.java
│   ├── WorkoutParseException.java
│   └── ParsedWorkout.java
│
├── workout/
│   ├── domain/
│   │   ├── Workout.java
│   │   ├── Exercise.java
│   │   └── WorkoutSet.java
│   │
│   ├── application/
│   │   └── WorkoutService.java
│   │
│   └── persistence/
│       ├── WorkoutRepository.java
│       ├── ExerciseRepository.java
│       └── WorkoutSetRepository.java
│
├── comparison/
│   ├── WorkoutComparisonService.java
│   ├── ComparisonResult.java
│   └── ExerciseComparison.java
│
└── common/
    └── ...
```

## Responsibilities

### `GymTrackerBot`
Receives Telegram updates.

### `TelegramUpdateHandler`
Determines whether the update is:
- normal text;
- command;
- inline-button callback.

### Command handlers
Process commands such as `/training` and `/exercise`.

### `WorkoutParser`
Converts raw workout text into domain/application input.

### `WorkoutService`
Contains workout business operations:
- create;
- get;
- list recent;
- get exercise history;
- update;
- delete.

### `WorkoutComparisonService`
Compares the current exercise with its previous occurrence and produces comparison data.

### Formatters
Convert application results into Telegram messages.

### Repositories
Hide database access from business logic.

---

# 7. Implementation stages

## Stage 1 — project bootstrap
- Create Maven project.
- Configure Java 17.
- Configure Spring Boot.
- Add SQLite and Spring Data JDBC.
- Add Telegram Bot API dependency.
- Add JUnit 5 and Mockito.
- Configure `application.yml`.
- Configure Telegram bot token through an environment variable.

## Stage 2 — database
- Create `schema.sql`.
- Create `workout`.
- Create `workout_exercise`.
- Create `workout_set`.
- Add foreign keys and useful indexes.
- Verify persistence against SQLite.

## Stage 3 — domain model
Implement:
- `Workout`;
- `Exercise`;
- `WorkoutSet`.

Keep the model independent of Telegram.

## Stage 4 — parser
Implement the workout text parser.

Support:
- exercise names;
- multiple sets;
- decimal weights;
- `bw`;
- blank lines;
- comments;
- validation errors.

Write parser tests before integrating it with Telegram.

## Stage 5 — workout persistence/service
Implement:
- save workout;
- retrieve workout;
- recent workouts;
- exercise history;
- update;
- delete.

Ensure workout → exercises → sets are persisted consistently.

## Stage 6 — Telegram input
Implement:
- receiving ordinary text;
- `/start`;
- basic error handling;
- parsing and saving workouts;
- formatted response.

## Stage 7 — comparison
Implement:
- finding previous occurrence of each exercise;
- comparing current and previous sets;
- detecting useful progress information;
- formatting comparison for Telegram.

## Stage 8 — history
Implement:
- `/training`;
- recent workout list;
- workout details;
- `/exercise <name>`;
- inline navigation.

## Stage 9 — editing and deletion
Implement:
- edit workflow;
- workout replacement;
- delete workflow;
- delete confirmation;
- recalculation of comparison after editing.

## Stage 10 — polish
- Improve Telegram formatting.
- Improve parser error messages.
- Add edge-case validation.
- Add logging.
- Handle unexpected Telegram/API/database errors.
- Verify restart behavior and SQLite persistence.

---

# 8. Testing

Testing should be focused on business-critical parts rather than trying to test every trivial getter/setter.

## 8.1 Parser tests — highest priority

Test valid inputs:

```text
Bench press
80 x 10
80 x 8
75 x 10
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

Test comments:

```text
Bench press
80 x 10

# Good workout
```

Test invalid input:
- missing repetitions;
- missing weight;
- malformed separator;
- non-numeric weight;
- non-numeric repetitions;
- empty exercise;
- set before an exercise;
- malformed `bw`.

## 8.2 Comparison tests

Verify:
- previous exercise is found correctly;
- comparison uses the previous occurrence of that exercise;
- no history produces an empty/first-record result;
- heavier best set is detected;
- unchanged result is handled;
- lower weight is handled;
- different number of sets is handled;
- `bw` exercises are compared correctly.

## 8.3 Service tests

Test:
- saving a workout;
- retrieving it;
- listing recent workouts;
- retrieving exercise history;
- editing;
- deleting.

Mock repositories where appropriate.

## 8.4 Repository/integration tests

Use a test SQLite database to verify:
- schema;
- foreign keys;
- workout → exercises → sets persistence;
- update behavior;
- cascade deletion.

## 8.5 Telegram handler tests

Verify that:
- ordinary text is passed to the parser;
- `/training` invokes history logic;
- `/exercise` invokes exercise history;
- edit callbacks start the edit flow;
- delete requires confirmation;
- parser errors are returned to the user.

Telegram API itself does not need to be tested against the real service in unit tests.

## 8.6 End-to-end smoke test

Before considering MVP complete, verify manually:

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

---

# 9. Future extensions

The initial architecture intentionally leaves room for:

- progress charts;
- personal records (PR);
- estimated 1RM;
- training volume;
- exercise progression analysis;
- more detailed statistics.

These should be added later without changing the basic input format.

The MVP should remain centered around one principle:

> **Send a workout in a simple text format → it is saved automatically → the bot immediately shows how it compares with the previous performance.**
