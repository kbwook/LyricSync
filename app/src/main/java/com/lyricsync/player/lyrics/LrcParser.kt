package com.lyricsync.player.lyrics

import com.lyricsync.player.data.model.LyricLine
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.data.model.LyricsSource

/**
 * 표준 LRC(`[mm:ss.xx]`, `[mm:ss.xxx]`, 다중 타임스탬프, `[offset:...]`) 및
 * 일반 텍스트 가사를 파싱하고, 현재 재생 위치에 맞는 활성 소절을 고속 탐색합니다.
 */
object LrcParser {

    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
    private val OFFSET_REGEX = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val META_TAG_REGEX = Regex("""^\[(?:ar|ti|al|by|length|re|ve|au):.*]$""", RegexOption.IGNORE_CASE)

    fun parse(
        rawText: String,
        source: LyricsSource = LyricsSource.NONE,
        userOffsetMs: Long = 0L
    ): LyricsDocument {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) {
            return LyricsDocument(emptyList(), "", isSynced = false, source = source, offsetMs = userOffsetMs)
        }

        var headerOffsetMs = 0L
        val syncedLines = mutableListOf<LyricLine>()

        trimmed.lineSequence().forEach { rawLine ->
            val line = rawLine.trim()
            if (line.isEmpty()) return@forEach

            val offsetMatch = OFFSET_REGEX.find(line)
            if (offsetMatch != null) {
                headerOffsetMs = offsetMatch.groupValues[1].toLongOrNull() ?: 0L
                return@forEach
            }

            if (META_TAG_REGEX.matches(line)) return@forEach

            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isNotEmpty()) {
                val lyricText = TIMESTAMP_REGEX.replace(line, "").trim()
                for (m in matches) {
                    val min = m.groupValues[1].toLongOrNull() ?: 0L
                    val sec = m.groupValues[2].toLongOrNull() ?: 0L
                    val fracStr = m.groupValues[3]
                    val ms = when (fracStr.length) {
                        0 -> 0L
                        1 -> (fracStr.toLongOrNull() ?: 0L) * 100L
                        2 -> (fracStr.toLongOrNull() ?: 0L) * 10L
                        else -> fracStr.take(3).toLongOrNull() ?: 0L
                    }
                    val totalMs = (min * 60_000L + sec * 1_000L + ms - headerOffsetMs).coerceAtLeast(0L)
                    syncedLines.add(LyricLine(timestampMs = totalMs, text = lyricText))
                }
            }
        }

        return if (syncedLines.isNotEmpty()) {
            val sorted = syncedLines.sortedBy { it.timestampMs }
            LyricsDocument(
                lines = sorted,
                rawText = trimmed,
                isSynced = true,
                source = source,
                offsetMs = userOffsetMs
            )
        } else {
            val plainLines = trimmed.lines().map { LyricLine(timestampMs = -1L, text = it.trim()) }
            LyricsDocument(
                lines = plainLines,
                rawText = trimmed,
                isSynced = false,
                source = source,
                offsetMs = 0L
            )
        }
    }

    /**
     * 현재 재생 위치(positionMs)에 해당하는 활성 가사 줄 인덱스를 이진 탐색으로 반환합니다.
     * offsetMs > 0 이면 가사를 더 빠르게 표시, offsetMs < 0 이면 가사를 더 느리게 표시합니다.
     */
    fun findActiveLineIndex(lines: List<LyricLine>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (lines.isEmpty()) return -1
        val adjustedPos = positionMs + offsetMs
        if (adjustedPos < lines.first().timestampMs) return -1

        var low = 0
        var high = lines.lastIndex
        var result = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (lines[mid].timestampMs <= adjustedPos) {
                result = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return result
    }

    /**
     * 싱크 오프셋이 적용된 LRC 텍스트를 생성합니다 (태그 영구 임베딩용).
     */
    fun applyOffsetToLrc(rawText: String, offsetMs: Long): String {
        if (offsetMs == 0L) return rawText
        val doc = parse(rawText)
        if (!doc.isSynced) return rawText
        return doc.lines.joinToString("\n") { line ->
            val shifted = (line.timestampMs - offsetMs).coerceAtLeast(0L)
            "${formatTimestamp(shifted)}${line.text}"
        }
    }

    fun formatTimestamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val minutes = clamped / 60_000L
        val seconds = (clamped % 60_000L) / 1_000L
        val centis = (clamped % 1_000L) / 10L
        return "[%02d:%02d.%02d]".format(minutes, seconds, centis)
    }
}
