package com.example.gymtracker.telegram;

/**
 * Wraps Telegram API errors thrown by the transport layer into an unchecked exception.
 */
public class TelegramMessagingException extends RuntimeException {

    public TelegramMessagingException(String message, Throwable cause) {
        super(message, cause);
    }
}