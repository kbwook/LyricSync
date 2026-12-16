package com.lyricsync.player.data.model

import android.content.IntentSender
import android.net.Uri

data class AudioTrack(
    val id: Long,
    val contentUri: Uri,
    val filePath: String,
    val displayName: String,
    val title: String,
    val artist: String,
    val album: String,
    val albumArtist: String = "",
    val genre: String = "",
    val year: String = "",
    val trackNumber: Int = 0,
    val durationMs: Long,
    val bitrate: Int = 0,
    val sampleRate: Int = 0,
    val mimeType: String = "",
    val albumArtUri: Uri? = null,
    val folderPath: String = "",
    val folderName: String = ""
) {
    val isArtistMissing: Boolean
        get() = artist.isBlank() ||
            artist.equals("<unknown>", ignoreCase = true) ||
            artist.equals("unknown", ignoreCase = true) ||
            artist.equals("알 수 없는 아티스트", ignoreCase = true)

    val isAlbumMissing: Boolean
        get() = album.isBlank() ||
            album.equals("<unknown>", ignoreCase = true) ||
            album.equals("unknown", ignoreCase = true) ||
            album.equals(folderName, ignoreCase = true)

    val isTitleLikeFilename: Boolean
        get() {
            val baseName = displayName.substringBeforeLast('.')
            return title.isBlank() ||
                title.equals(baseName, ignoreCase = true) ||
                Regex("^\\d{1,3}[._\\-\\s]+.*").matches(title) ||
                title.contains(" - ")
        }

    val hasMissingBasicTags: Boolean
        get() = isArtistMissing || isTitleLikeFilename

    val formatLabel: String
        get() {
            val ext = displayName.substringAfterLast('.', "").uppercase().ifBlank {
                mimeType.substringAfterLast('/').uppercase()
            }
            val kbps = if (bitrate > 0) "${bitrate / 1000}kbps" else null
            return listOfNotNull(ext.ifBlank { null }, kbps).joinToString(" · ")
        }
}

data class LyricLine(
    val timestampMs: Long,
    val text: String
)

enum class LyricsSource {
    EMBEDDED_TAG,
    LOCAL_LRC_FILE,
    ONLINE_LRCLIB,
    MANUAL_EDIT,
    CACHED_DB,
    NONE
}

data class LyricsDocument(
    val lines: List<LyricLine>,
    val rawText: String,
    val isSynced: Boolean,
    val source: LyricsSource,
    val offsetMs: Long = 0L
) {
    val isEmpty: Boolean get() = lines.isEmpty() && rawText.isBlank()
}

data class LyricsCandidate(
    val id: String,
    val trackName: String,
    val artistName: String,
    val albumName: String,
    val durationSec: Double,
    val syncedLyrics: String?,
    val plainLyrics: String?,
    val instrumental: Boolean = false,
    val providerName: String = "LRCLIB",
    val matchScore: Int = 0
) {
    val hasSynced: Boolean get() = !syncedLyrics.isNullOrBlank()
    val bestLyricsText: String get() = syncedLyrics?.takeIf { it.isNotBlank() } ?: plainLyrics.orEmpty()
}

enum class MetadataSource {
    GEMINI_AI,
    LYRICS_REVERSE_LOOKUP,
    FILENAME_HEURISTIC,
    ITUNES_SEARCH,
    MUSICBRAINZ,
    MANUAL
}

data class MetadataCandidate(
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val trackNumber: String = "",
    val durationMs: Long = 0L,
    val artworkUrl: String? = null,
    val source: MetadataSource,
    val confidence: Int = 0,
    val lyricsVerified: Boolean = false,
    val verifiedLyricsText: String? = null
)

sealed class TagWriteResult {
    data object Success : TagWriteResult()
    data class RequiresWritePermission(val intentSender: IntentSender) : TagWriteResult()
    data class UnsupportedFormat(val extension: String) : TagWriteResult()
    data class Error(val message: String) : TagWriteResult()
}

enum class ReverbPreset(val label: String, val roomSize: Float, val damping: Float) {
    OFF("끄기", 0f, 0.5f),
    SMALL_ROOM("작은 방", 0.35f, 0.65f),
    STUDIO("스튜디오", 0.50f, 0.55f),
    HALL("콘서트 홀", 0.72f, 0.40f),
    STADIUM("스타디움", 0.88f, 0.25f)
}

enum class AudioOutputType(val label: String) {
    SPEAKER("스피커"),
    WIRED_HEADPHONE("유선 헤드폰"),
    USB_AUDIO("USB 오디오"),
    BLUETOOTH("블루투스")
}

data class AudioOutputDevice(
    val profileKey: String,
    val displayName: String,
    val deviceType: AudioOutputType
)

data class PlaybackTransitionSettings(
    val fadeInOutEnabled: Boolean = true,
    val crossfadeSeconds: Int = 0 // 0 = Gapless, 1..8 = Crossfade
)

data class BatchProgressState(
    val isRunning: Boolean = false,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val taggedCount: Int = 0,
    val lyricsEmbeddedCount: Int = 0,
    val currentTrackTitle: String = "",
    val completedMessage: String? = null
)

enum class PlayerDisplayMode(val displayName: String, val description: String) {
    MIXED("혼합 모드", "가사 있으면 가사, 없으면 이퀄라이저"),
    VISUALIZER("이퀄라이저 모드", "항상 동적 이퀄라이저 표시"),
    LYRICS("가사 모드", "항상 가사 화면 표시"),
    MINIMAL("미니멀 모드", "가사·이퀄라이저 없이 음표 표시");

    companion object {
        fun fromName(name: String?): PlayerDisplayMode {
            return entries.firstOrNull { it.name == name } ?: MIXED
        }
    }
}

data class DspSettings(
    val enabled: Boolean = false,
    val eqEnabled: Boolean = true,
    val is20Band: Boolean = false,
    val bandGainsDb: List<Float> = List(10) { 0f },
    val xBassLevel: Float = 0f,          // 0.0 .. 1.0
    val xWideLevel: Float = 0f,          // 0.0 .. 1.0
    val crystalizerLevel: Float = 0f,    // 0.0 .. 1.0
    val reverbPreset: ReverbPreset = ReverbPreset.OFF,
    val reverbLevel: Float = 0f,         // 0.0 .. 1.0
    val replayGainEnabled: Boolean = true,
    val agcEnabled: Boolean = false,
    val currentTrackReplayGainDb: Float? = null,
    val presetName: String = "Flat"
) {
    val hasActiveEq: Boolean
        get() = bandGainsDb.any { kotlin.math.abs(it) > 0.05f }

    val hasActiveSfx: Boolean
        get() = xBassLevel > 0.01f ||
            xWideLevel > 0.01f ||
            crystalizerLevel > 0.01f ||
            (reverbPreset != ReverbPreset.OFF && reverbLevel > 0.01f)

    val hasActiveEffects: Boolean
        get() = hasActiveEq || hasActiveSfx
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
    STOP_AFTER_CURRENT
}

data class AbRepeatState(
    val pointAMs: Long? = null,
    val pointBMs: Long? = null
) {
    val isActive: Boolean get() = pointAMs != null && pointBMs != null && pointBMs > pointAMs
}

data class UserPlaylist(
    val id: Long,
    val name: String,
    val trackIds: List<Long> = emptyList()
)

data class SleepTimerState(
    val remainingSeconds: Long = 0L,
    val stopAfterCurrentTrack: Boolean = false
) {
    val isActive: Boolean get() = remainingSeconds > 0L || stopAfterCurrentTrack
}
