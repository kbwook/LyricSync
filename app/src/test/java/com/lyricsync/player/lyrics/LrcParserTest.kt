package com.lyricsync.player.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun parsesSyncedLrcWithMultipleTimestampsAndFindsActiveLine() {
        val raw = """
            [ti:밤편지]
            [ar:IU]
            [00:10.50]이 밤 그날의 반딧불을
            [00:15.00][01:05.20]당신의 창 가까이 보낼게요
            [00:22.30]사랑한다는 말이에요
        """.trimIndent()

        val doc = LrcParser.parse(raw)
        assertTrue(doc.isSynced)
        assertEquals(4, doc.lines.size)
        assertEquals(10_500L, doc.lines[0].timestampMs)
        assertEquals(15_000L, doc.lines[1].timestampMs)
        assertEquals(22_300L, doc.lines[2].timestampMs)
        assertEquals(65_200L, doc.lines[3].timestampMs)

        assertEquals(-1, LrcParser.findActiveLineIndex(doc.lines, 5_000L))
        assertEquals(0, LrcParser.findActiveLineIndex(doc.lines, 12_000L))
        assertEquals(1, LrcParser.findActiveLineIndex(doc.lines, 15_000L))
        assertEquals(2, LrcParser.findActiveLineIndex(doc.lines, 30_000L))
        assertEquals(3, LrcParser.findActiveLineIndex(doc.lines, 70_000L))
    }

    @Test
    fun fallsBackToPlainLyricsWhenNoTimestamps() {
        val raw = "첫 번째 줄\n두 번째 줄\n세 번째 줄"
        val doc = LrcParser.parse(raw)
        assertFalse(doc.isSynced)
        assertEquals(3, doc.lines.size)
        assertEquals("두 번째 줄", doc.lines[1].text)
    }

    @Test
    fun appliesOffsetWhenBakingLrc() {
        val raw = "[00:10.00]Line 1\n[00:20.50]Line 2"
        val shifted = LrcParser.applyOffsetToLrc(raw, offsetMs = 1_500L)
        val parsed = LrcParser.parse(shifted)
        assertEquals(8_500L, parsed.lines[0].timestampMs)
        assertEquals(19_000L, parsed.lines[1].timestampMs)
    }
}
