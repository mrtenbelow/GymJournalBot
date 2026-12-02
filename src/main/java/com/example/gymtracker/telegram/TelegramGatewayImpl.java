package com.example.gymtracker.telegram;

import com.example.gymtracker.common.TextChunker;
import org.telegram.telegrambots.meta.api.methods.AnswerCallbackQuery;
import org.telegram.telegrambots.meta.api.methods.botapimethods.BotApiMethod;
import org.telegram.telegrambots.meta.api.methods.send.SendMessage;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.InlineKeyboardMarkup;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardButton;
import org.telegram.telegrambots.meta.api.objects.replykeyboard.buttons.InlineKeyboardRow;
import org.telegram.telegrambots.meta.exceptions.TelegramApiException;
import org.telegram.telegrambots.meta.generics.TelegramClient;

import java.util.List;

/**
 * Telegram transport backed by the telegrambots client (long polling).
 */
public class TelegramGatewayImpl implements TelegramGateway {

    private final TelegramClient client;

    public TelegramGatewayImpl(TelegramClient client) {
        this.client = client;
    }

    @Override
    public void sendText(long chatId, String text) {
        if (text == null || text.isBlank()) {
            return;
        }
        List<String> chunks = TextChunker.chunk(text);
        for (int i = 0; i < chunks.size(); i++) {
            execute(SendMessage.builder().chatId(chatId).text(chunks.get(i)).build());
        }
    }

    @Override
    public void sendTextWithKeyboard(long chatId, String text, List<List<InlineButton>> buttons) {
        if (text == null || text.isBlank()) {
            return;
        }
        List<String> chunks = TextChunker.chunk(text);
        for (int i = 0; i < chunks.size(); i++) {
            boolean isLast = (i == chunks.size() - 1);
            SendMessage sendMessage = SendMessage.builder()
                    .chatId(chatId)
                    .text(chunks.get(i))
                    .replyMarkup(isLast && buttons != null && !buttons.isEmpty() ? buildKeyboard(buttons) : null)
                    .build();
            execute(sendMessage);
        }
    }

    @Override
    public void answerCallbackQuery(String callbackQueryId) {
        execute(AnswerCallbackQuery.builder().callbackQueryId(callbackQueryId).build());
    }

    private InlineKeyboardMarkup buildKeyboard(List<List<InlineButton>> rows) {
        InlineKeyboardMarkup.InlineKeyboardMarkupBuilder builder = InlineKeyboardMarkup.builder();
        for (List<InlineButton> row : rows) {
            builder.keyboardRow(toRow(row));
        }
        return builder.build();
    }

    private InlineKeyboardRow toRow(List<InlineButton> buttons) {
        return new InlineKeyboardRow(buttons.stream()
                .map(button -> InlineKeyboardButton.builder()
                        .text(button.text())
                        .callbackData(button.callbackData())
                        .build())
                .toList());
    }

    private void execute(BotApiMethod<?> method) {
        try {
            client.execute(method);
        } catch (TelegramApiException e) {
            throw new TelegramMessagingException("Unable to send Telegram message", e);
        }
    }
}
