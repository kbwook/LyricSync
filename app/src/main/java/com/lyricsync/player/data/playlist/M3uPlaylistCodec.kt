package com.lyricsync.player.data.playlist

import com.lyricsync.player.data.model.AudioTrack
import java.io.File

/**
 * 표준 M3U / M3U8 플레이리스트 내보내기(#EXTM3U / #EXTINF) 및 가져오기 파서.
 */
object M3uPlaylistCodec {

    fun encode(playlistName: String, tracks: List<AudioTrack>): String {
        val sb = StringBuilder()
        sb.appendLine("#EXTM3U")
        sb.appendLine("#PLAYLIST:$playlistName")
        for (track in tracks) {
            val sec = (track.durationMs / 1000L).coerceAtLeast(0L)
            val artistPart = if (track.isArtistMissing) "" else "${track.artist} - "
            sb.appendLine("#EXTINF:$sec,$artistPart${track.title}")
            val location = track.filePath.ifBlank { track.displayName }
            sb.appendLine(location)
        }
        return sb.toString()
    }

    /**
     * M3U/M3U8 텍스트에서 트랙 경로/파일명 목록을 추출합니다.
     */
    fun parseEntries(m3uContent: String): List<String> {
        return m3uContent.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .toList()
    }

    /**
     * 파싱된 M3U 항목들을 로컬 라이브러리 트랙과 매칭합니다 (전체 경로 우선 → 파일명 매칭 폴백).
     */
    fun matchTracks(entries: List<String>, libraryTracks: List<AudioTrack>): List<AudioTrack> {
        if (entries.isEmpty() || libraryTracks.isEmpty()) return emptyList()

        val byPath = libraryTracks
            .filter { it.filePath.isNotBlank() }
            .associateBy { it.filePath.replace('\\', '/').lowercase() }
        val byFileName = libraryTracks.associateBy { it.displayName.lowercase() }

        val matched = mutableListOf<AudioTrack>()
        for (entry in entries) {
            val normalized = entry.replace('\\', '/').lowercase()
            val direct = byPath[normalized]
            if (direct != null) {
                matched.add(direct)
                continue
            }
            val fileName = File(normalized).name
            val byName = byFileName[fileName]
            if (byName != null) {
                matched.add(byName)
            }
        }
        return matched
    }
}
