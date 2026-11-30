package com.example.gymtracker.telegram;

import java.util.List;

/**
 * Abstraction over sending Telegram messages. Keeps the business logic independent of the
 * concrete Telegram client so that everything can be unit-tested with a mock.
 */
public interface TelegramGateway {

    void sendText(long chatId, String text);

    void sendTextWithKeyboard(long chatId, String text, List<List<InlineButton>> buttons);

    void answerCallbackQuery(String callbackQueryId);
}