package com.example.gymtracker.common;

import java.util.ArrayList;
import java.util.List;

/**
 * Splits long texts into chunks that do not exceed the Telegram message limit.
 */
public final class TextChunker {

    public static final int MAX_MESSAGE_LENGTH = 4000;

    private TextChunker() {
    }

    public static List<String> chunk(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        if (text.length() <= MAX_MESSAGE_LENGTH) {
            return List.of(text);
        }

        List<String> chunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String paragraph : text.split("\\n\\n")) {
            if (paragraph.length() > MAX_MESSAGE_LENGTH) {
                flush(current, chunks);
                chunks.addAll(hardCut(paragraph));
                continue;
            }
            boolean fits = current.isEmpty()
                    || current.length() + 1 + paragraph.length() <= MAX_MESSAGE_LENGTH;
            if (!fits) {
                flush(current, chunks);
            }
            if (!current.isEmpty()) {
                current.append("\n\n");
            }
            current.append(paragraph);
        }
        flush(current, chunks);
        return chunks;
    }

    private static void flush(StringBuilder current, List<String> chunks) {
        if (!current.isEmpty()) {
            chunks.add(current.toString());
            current.setLength(0);
        }
    }

    private static List<String> hardCut(String text) {
        List<String> pieces = new ArrayList<>();
        for (int start = 0; start < text.length(); start += MAX_MESSAGE_LENGTH) {
            int end = Math.min(text.length(), start + MAX_MESSAGE_LENGTH);
            pieces.add(text.substring(start, end));
        }
        return pieces;
    }
}