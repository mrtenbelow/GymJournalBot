package com.example.gymtracker.telegram;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks pending "edit workout" sessions with a composite key of chat ID + Telegram user ID.
 *
 * <p>Each session expires after 30 minutes of inactivity. Expired sessions are cleaned up
 * on every access.
 */
@Component
public class EditSessionStore {

    private static final Logger log = LoggerFactory.getLogger(EditSessionStore.class);
    private static final Duration TTL = Duration.ofMinutes(30);

    private final Map<EditSessionKey, EditSession> pendingEdits = new ConcurrentHashMap<>();
    private final Clock clock;

    public EditSessionStore(Clock clock) {
        this.clock = clock;
    }

    public void start(long chatId, long telegramUserId, long workoutId) {
        pendingEdits.put(new EditSessionKey(chatId, telegramUserId), new EditSession(workoutId, clock.instant()));
    }

    public Optional<Long> get(long chatId, long telegramUserId) {
        EditSessionKey key = new EditSessionKey(chatId, telegramUserId);
        EditSession session = pendingEdits.get(key);
        if (session == null) {
            return Optional.empty();
        }
        if (Duration.between(session.timestamp(), clock.instant()).compareTo(TTL) > 0) {
            pendingEdits.remove(key);
            log.info("Edit session expired for chat {} user {}", chatId, telegramUserId);
            return Optional.empty();
        }
        return Optional.of(session.workoutId());
    }

    public boolean clear(long chatId, long telegramUserId) {
        return pendingEdits.remove(new EditSessionKey(chatId, telegramUserId)) != null;
    }

    public record EditSessionKey(long chatId, long telegramUserId) {}

    private record EditSession(long workoutId, Instant timestamp) {}
}
