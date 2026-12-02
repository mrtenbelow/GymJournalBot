package com.example.gymtracker.telegram.command;

import org.telegram.telegrambots.meta.api.objects.message.Message;

/**
 * Strategy for bot commands such as {@code /training} and {@code /exercise}.
 */
public interface CommandHandler {

    /**
     * @param command the command without arguments, e.g. {@code /training}
     * @return {@code true} when this handler owns the command
     */
    boolean supports(String command);

    /**
     * @param message   the message with the text set to the full command
     * @param arguments text after the command, already trimmed (may be empty)
     * @param telegramUserId the Telegram user ID of the sender
     */
    void handle(Message message, String arguments, long telegramUserId);
}
