package com.lyricsync.player.data.remote

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.MetadataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * Gemini API (gemini-2.5-flash-lite)를 이용해 오디오 파일명, 폴더 경로, 기존 태그에서
 * 노래 제목(title), 가수/그룹(artist, albumArtist), 음반 타이틀(album), 발매 연도를
 * 구조화된 JSON으로 정확히 분류하는 AI 메타데이터 분류기.
 */
class GeminiMetadataClassifier(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {
    companion object {
        private const val MODEL_NAME = "gemini-2.5-flash-lite"
        private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_NAME:generateContent"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        // 무료 등급 15 RPM 제한을 넘지 않도록 호출 간 최소 간격 보호 (약 4.2초)
        private const val MIN_INTERVAL_MS = 4_200L

        fun maskApiKey(key: String): String {
            val trimmed = key.trim()
            if (trimmed.length <= 8) return if (trimmed.isBlank()) "" else "****"
            return "${trimmed.take(4)}...${trimmed.takeLast(4)}"
        }
    }

    private val rateLimitMutex = Mutex()
    private var lastCallAtMs = 0L

    suspend fun classify(
        track: AudioTrack,
        apiKey: String
    ): MetadataCandidate? = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) return@withContext null

        val prompt = buildString {
            appendLine("You are a music metadata expert. Analyze the audio file name, folder path, and existing raw tags, and extract the clean official song metadata.")
            appendLine("Remove track numbers (e.g. '02. ', '01 - '), bitrates ('320kbps', 'FLAC'), brackets ('[Official MV]', '(Remastered)'), and file extensions.")
            appendLine("Return ONLY valid JSON with exact keys: title, artist, albumArtist, album, year, trackNumber, confidence.")
            appendLine("- title: official song title (keep original Korean/English/Japanese language)")
            appendLine("- artist: primary singer or band/group name")
            appendLine("- albumArtist: band/group or album artist name (same as artist if solo/band)")
            appendLine("- album: album or OST title if inferable, otherwise empty string")
            appendLine("- year: 4-digit release year if known, otherwise empty string")
            appendLine("- trackNumber: numeric track number if present in filename, otherwise empty string")
            appendLine("- confidence: integer 0..100 representing certainty")
            appendLine()
            appendLine("FileName: ${track.displayName}")
            appendLine("FolderPath: ${track.folderPath}")
            appendLine("RawTitleTag: ${track.title}")
            appendLine("RawArtistTag: ${track.artist}")
            appendLine("RawAlbumTag: ${track.album}")
            if (track.durationMs > 0L) {
                appendLine("DurationSeconds: ${track.durationMs / 1000L}")
            }
        }

        val payload = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt)))),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.1f,
                responseMimeType = "application/json"
            )
        )

        rateLimitMutex.withLock {
            val elapsed = System.currentTimeMillis() - lastCallAtMs
            if (lastCallAtMs > 0L && elapsed < MIN_INTERVAL_MS) {
                delay(MIN_INTERVAL_MS - elapsed)
            }
            lastCallAtMs = System.currentTimeMillis()
        }

        try {
            val req = Request.Builder()
                .url("$BASE_URL?key=$key")
                .post(gson.toJson(payload).toRequestBody(JSON_MEDIA_TYPE))
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) return@withContext null

                val parsedResp = gson.fromJson(body, GeminiResponse::class.java)
                val rawJson = parsedResp.candidates
                    ?.firstOrNull()
                    ?.content
                    ?.parts
                    ?.firstOrNull()
                    ?.text
                    ?.trim()
                    ?.removePrefix("```json")
                    ?.removePrefix("```")
                    ?.removeSuffix("```")
                    ?.trim()
                    ?: return@withContext null

                val meta = gson.fromJson(rawJson, ClassifiedMetadataDto::class.java) ?: return@withContext null
                val title = meta.title?.trim().orEmpty()
                val artist = meta.artist?.trim().orEmpty()
                if (title.isBlank()) return@withContext null

                MetadataCandidate(
                    title = title,
                    artist = artist,
                    album = meta.album?.trim().orEmpty(),
                    albumArtist = meta.albumArtist?.trim().orEmpty().ifBlank { artist },
                    year = meta.year?.trim().orEmpty().take(4),
                    trackNumber = meta.trackNumber?.trim().orEmpty(),
                    source = MetadataSource.GEMINI_AI,
                    confidence = (meta.confidence ?: 85).coerceIn(50, 96)
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 설정 화면에서 Gemini API 키 연결 상태를 빠르게 테스트합니다.
     */
    suspend fun testApiKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val key = apiKey.trim()
        if (key.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("API 키가 비어 있습니다."))
        }
        val payload = GeminiRequest(
            contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = "Reply with JSON: {\"ok\": true}")))),
            generationConfig = GeminiGenerationConfig(
                temperature = 0.0f,
                responseMimeType = "application/json"
            )
        )
        try {
            val req = Request.Builder()
                .url("$BASE_URL?key=$key")
                .post(gson.toJson(payload).toRequestBody(JSON_MEDIA_TYPE))
                .build()
            client.newCall(req).execute().use { resp ->
                when {
                    resp.isSuccessful -> Result.success("Gemini AI 연결 성공 ($MODEL_NAME)")
                    resp.code == 400 || resp.code == 403 -> Result.failure(IllegalStateException("API 키가 유효하지 않거나 권한이 없습니다 (HTTP ${resp.code})"))
                    resp.code == 429 -> Result.failure(IllegalStateException("요청 한도 초과(429). 잠시 후 다시 시도해 주세요."))
                    else -> Result.failure(IllegalStateException("연결 실패 (HTTP ${resp.code})"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private data class GeminiRequest(
        val contents: List<GeminiContent>,
        val generationConfig: GeminiGenerationConfig
    )

    private data class GeminiContent(
        val parts: List<GeminiPart>
    )

    private data class GeminiPart(
        val text: String
    )

    private data class GeminiGenerationConfig(
        val temperature: Float,
        val responseMimeType: String
    )

    private data class GeminiResponse(
        @SerializedName("candidates") val candidates: List<GeminiCandidateDto>?
    )

    private data class GeminiCandidateDto(
        @SerializedName("content") val content: GeminiContentDto?
    )

    private data class GeminiContentDto(
        @SerializedName("parts") val parts: List<GeminiPartDto>?
    )

    private data class GeminiPartDto(
        @SerializedName("text") val text: String?
    )

    private data class ClassifiedMetadataDto(
        @SerializedName("title") val title: String?,
        @SerializedName("artist") val artist: String?,
        @SerializedName("albumArtist") val albumArtist: String?,
        @SerializedName("album") val album: String?,
        @SerializedName("year") val year: String?,
        @SerializedName("trackNumber") val trackNumber: String?,
        @SerializedName("confidence") val confidence: Int?
    )
}
