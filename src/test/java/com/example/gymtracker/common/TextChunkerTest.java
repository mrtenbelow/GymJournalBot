package com.example.gymtracker.common;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextChunkerTest {

    @Test
    void shortTextStaysInOneChunk() {
        assertEquals(List.of("hello"), TextChunker.chunk("hello"));
    }

    @Test
    void emptyTextProducesNoChunks() {
        assertTrue(TextChunker.chunk("").isEmpty());
        assertTrue(TextChunker.chunk("   ").isEmpty());
    }

    @Test
    void longTextIsSplitAtParagraphBoundaries() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 200; i++) {
            if (i > 0) {
                sb.append("\n\n");
            }
            sb.append("paragraph ").append(i).append(" with some content");
        }
        List<String> chunks = TextChunker.chunk(sb.toString());

        assertTrue(chunks.size() > 1);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= TextChunker.MAX_MESSAGE_LENGTH);
        }
        assertEquals(sb.toString(), String.join("\n\n", chunks));
    }

    @Test
    void oversizedSingleParagraphIsHardCut() {
        String paragraph = "a".repeat(10_000);
        List<String> chunks = TextChunker.chunk(paragraph);

        assertTrue(chunks.size() > 2);
        for (String chunk : chunks) {
            assertTrue(chunk.length() <= TextChunker.MAX_MESSAGE_LENGTH);
        }
    }
}