package com.lyricsync.player.data.tag

import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.MetadataSource

/**
 * 오디오 태그가 비어있거나 불완전할 때 파일명 및 상위 폴더 경로에서
 * 노래 제목, 가수/그룹, 앨범, 트랙 번호를 추론하는 휴리스틱 파서.
 */
object FilenameMetadataParser {

    private val JUNK_BRACKETS = Regex(
        """[\[\(\{【][^\]\)\}】]*(?:320k|256k|192k|128k|flac|wav|mp3|m4a|24bit|16bit|96khz|48khz|44\.1khz|official\s*(?:mv|m/v|video|audio|lyric)|lyrics?|hq|hd|hi-res|remaster(?:ed)?|www\.|멜론|지니|벅스|음원)[^\]\)\}】]*[\]\)\}】]""",
        RegexOption.IGNORE_CASE
    )

    private val LEADING_TRACK_NUM = Regex("""^(?:(\d{1,2})[-.])?(\d{1,3})\s*(?:[.\-_)\]]\s*|\s+(?=\S))""")
    private val BRACKET_ARTIST_PREFIX = Regex("""^[\[\【]([^\]\】]{1,60})[\]\】]\s*(.+)$""")
    private val GENERIC_FOLDERS = setOf(
        "music", "download", "downloads", "audio", "songs", "mp3", "flac",
        "0", "emulated", "storage", "internal", "sdcard", "음악", "다운로드", "노래"
    )

    fun parse(fileName: String, folderPath: String = ""): MetadataCandidate {
        val rawBase = fileName.substringBeforeLast('.').trim()
        val cleaned = cleanJunk(rawBase)

        var trackNumber = ""
        var working = cleaned

        // 1. 앞부분 트랙 번호 추출 (예: "01. Artist - Title", "1-02 Title")
        val trackMatch = LEADING_TRACK_NUM.find(working)
        if (trackMatch != null) {
            val rest = working.removeRange(trackMatch.range).trim()
            if (rest.isNotBlank()) {
                trackNumber = trackMatch.groupValues[2].trimStart('0').ifBlank { "0" }
                working = rest
            }
        }

        var artist = ""
        var title = working
        var album = ""
        var confidence = 45

        // 2. "[아티스트] 제목" 또는 "【그룹】 제목" 패턴
        val bracketMatch = BRACKET_ARTIST_PREFIX.find(working)
        if (bracketMatch != null) {
            artist = bracketMatch.groupValues[1].trim()
            title = bracketMatch.groupValues[2].trim()
            confidence = 75
        } else {
            // 3. "아티스트 - 제목" / "아티스트 – 제목" / "아티스트 — 제목" / "아티스트 _ 제목" 패턴
            val dashSplit = splitArtistTitle(working)
            if (dashSplit != null) {
                artist = dashSplit.first
                title = dashSplit.second
                confidence = 80
            }
        }

        // 4. 폴더 경로에서 누락된 앨범 / 아티스트 보완
        val segments = folderPath
            .replace('\\', '/')
            .split('/')
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase() !in GENERIC_FOLDERS }

        if (segments.isNotEmpty()) {
            val parent = cleanJunk(segments.last())
            val parentSplit = splitArtistTitle(parent)
            if (parentSplit != null) {
                if (artist.isBlank()) artist = parentSplit.first
                if (album.isBlank()) album = parentSplit.second
                confidence = maxOf(confidence, 75)
            } else {
                if (album.isBlank()) album = parent
                if (artist.isBlank() && segments.size >= 2) {
                    val grandParent = cleanJunk(segments[segments.size - 2])
                    if (grandParent.isNotBlank()) {
                        artist = grandParent
                        confidence = maxOf(confidence, 70)
                    }
                }
            }
        }

        return MetadataCandidate(
            title = title.ifBlank { rawBase },
            artist = artist,
            album = album,
            albumArtist = artist,
            trackNumber = trackNumber,
            source = MetadataSource.FILENAME_HEURISTIC,
            confidence = confidence
        )
    }

    private fun cleanJunk(input: String): String {
        return input
            .replace(JUNK_BRACKETS, " ")
            .replace('_', ' ')
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
    }

    private fun splitArtistTitle(text: String): Pair<String, String>? {
        val separators = listOf(" - ", " – ", " — ", " ― ")
        for (sep in separators) {
            val idx = text.indexOf(sep)
            if (idx > 0 && idx + sep.length < text.length) {
                val left = text.substring(0, idx).trim()
                val right = text.substring(idx + sep.length).trim()
                if (left.isNotBlank() && right.isNotBlank()) {
                    return left to right
                }
            }
        }
        return null
    }
}
