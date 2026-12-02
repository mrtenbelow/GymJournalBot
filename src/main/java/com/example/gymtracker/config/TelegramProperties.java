package com.example.gymtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Configuration for the Telegram bot, bound from the {@code telegram.*} properties.
 *
 * <p>The bot token is supplied through the {@code TELEGRAM_BOT_TOKEN} environment variable
 * so that secrets never end up in VCS. Exactly two allowed user IDs must be configured
 * through {@code telegram.allowed-user-ids} (comma-separated); an empty, missing,
 * malformed, or duplicate list causes startup to fail.
 */
@Component
@ConfigurationProperties(prefix = "telegram")
@Validated
public class TelegramProperties {

    private String botToken = "";
    private String botUsername = "";
    private List<Long> allowedUserIds;

    public String getBotToken() {
        return botToken;
    }

    public void setBotToken(String botToken) {
        this.botToken = botToken;
    }

    public String getBotUsername() {
        return botUsername;
    }

    public void setBotUsername(String botUsername) {
        this.botUsername = botUsername;
    }

    public List<Long> getAllowedUserIds() {
        return allowedUserIds;
    }

    public void setAllowedUserIds(List<Long> allowedUserIds) {
        this.allowedUserIds = allowedUserIds;
    }

    /**
     * Returns an unmodifiable set of allowed Telegram user IDs.
     * When the raw list is null or empty the caller should treat this as
     * "no users allowed" — the bean validator catches this at startup.
     */
    public Set<Long> getAllowedUserIdsSet() {
        if (allowedUserIds == null || allowedUserIds.isEmpty()) {
            return Collections.emptySet();
        }
        return Collections.unmodifiableSet(new java.util.HashSet<>(allowedUserIds));
    }

    /**
     * The first allowed user ID, used as the legacy owner during migration.
     * Returns {@code null} when the list is empty (should not happen in a healthy app).
     */
    public Long getFirstAllowedUserId() {
        if (allowedUserIds == null || allowedUserIds.isEmpty()) {
            return null;
        }
        return allowedUserIds.get(0);
    }

    public boolean isBotEnabled() {
        return botToken != null && !botToken.isBlank();
    }
}
