package com.example.gymtracker.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration for the Telegram bot, bound from the {@code telegram.*} properties.
 *
 * <p>Only the bot token is strictly required; it is supplied through the
 * {@code TELEGRAM_BOT_TOKEN} environment variable so that secrets never end up in VCS.
 */
@Component
@ConfigurationProperties(prefix = "telegram")
public class TelegramProperties {

    private String botToken = "";
    private String botUsername = "";
    private Long allowedUserId;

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

    /**
     * Optional Telegram user id whitelist. When set, all other users are ignored.
     */
    public Long getAllowedUserId() {
        return allowedUserId;
    }

    public void setAllowedUserId(Long allowedUserId) {
        this.allowedUserId = allowedUserId;
    }

    public boolean isBotEnabled() {
        return botToken != null && !botToken.isBlank();
    }
}