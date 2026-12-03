package com.buddymc.buddy.api.client.daydream;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code GET /api/daydreams} 的 JSON 解析:只收有 pending 的会话,字段缺了给默认值,
 * 坏 JSON 不得抛到调用方。
 */
class DaydreamCardsTest {

    @Test
    void keepsOnlySessionsWithPending() {
        String json = """
                {"daydreams":[
                  {"session_id":"local:a","companion_id":"uuid-a","name":"大肥鱼",
                   "enabled":true,"can_dream":false,"state":"ready",
                   "pending":{"id":"dream-1","kind":"mine","title":"去挖点铁",
                              "why":"工具快坏了","evidence":["镐耐久 3","附近有铁矿"],
                              "sketch":"先下矿再回地面","risk":"safe",
                              "autonomy":"suggest","priority":70,"personaFit":60,
                              "dedupeKey":"k","createdAt":1790000000000}},
                  {"session_id":"local:b","companion_id":"uuid-b","name":"小胖",
                   "enabled":true,"can_dream":true,"state":"ready","pending":null}
                ]}
                """;

        List<DaydreamCards.Card> cards = DaydreamCards.parse(json);

        assertEquals(1, cards.size());
        DaydreamCards.Card card = cards.get(0);
        assertEquals("local:a", card.sessionId());
        assertEquals("uuid-a", card.companionId());
        assertEquals("大肥鱼", card.name());
        assertEquals("dream-1", card.ideaId());
        assertEquals("去挖点铁", card.title());
        assertEquals("工具快坏了", card.why());
        assertEquals(List.of("镐耐久 3", "附近有铁矿"), card.evidence());
        assertEquals("先下矿再回地面", card.sketch());
        assertEquals("safe", card.risk());
    }

    @Test
    void missingFieldsBecomeBlank() {
        String json = """
                {"daydreams":[{"session_id":"s","pending":{"id":"d"}}]}
                """;

        List<DaydreamCards.Card> cards = DaydreamCards.parse(json);

        assertEquals(1, cards.size());
        DaydreamCards.Card card = cards.get(0);
        assertEquals("s", card.sessionId());
        assertEquals("d", card.ideaId());
        assertEquals("", card.name());
        assertEquals("", card.title());
        assertTrue(card.evidence().isEmpty());
        assertEquals("", card.risk());
    }

    @Test
    void skipsPendingWithoutId() {
        String json = """
                {"daydreams":[{"session_id":"s","pending":{"title":"no id"}}]}
                """;

        assertTrue(DaydreamCards.parse(json).isEmpty());
    }

    @Test
    void brokenJsonIsEmpty() {
        assertTrue(DaydreamCards.parse("not json").isEmpty());
        assertTrue(DaydreamCards.parse("{}").isEmpty());
        assertTrue(DaydreamCards.parse("{\"daydreams\":42}").isEmpty());
    }
}
