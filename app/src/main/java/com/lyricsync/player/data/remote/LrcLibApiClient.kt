package com.lyricsync.player.data.remote

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.google.gson.reflect.TypeToken
import com.lyricsync.player.data.model.LyricsCandidate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * LRCLIB 공개 API 클라이언트 (https://lrclib.net/api).
 * 타임스탬프 싱크 가사(LRC) 및 일반 텍스트 가사의 정확 매칭 및 다중 버전 검색을 지원합니다.
 */
class LrcLibApiClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {

    companion object {
        private const val BASE_URL = "https://lrclib.net/api"
        private const val USER_AGENT = "LyricSync/1.0.0 (Android Music Player)"
    }

    suspend fun getExactMatch(
        trackName: String,
        artistName: String,
        albumName: String = "",
        durationMs: Long = 0L
    ): LyricsCandidate? = withContext(Dispatchers.IO) {
        if (trackName.isBlank() || artistName.isBlank()) return@withContext null
        try {
            val urlBuilder = "$BASE_URL/get".toHttpUrl().newBuilder()
                .addQueryParameter("track_name", trackName)
                .addQueryParameter("artist_name", artistName)
            if (albumName.isNotBlank()) {
                urlBuilder.addQueryParameter("album_name", albumName)
            }
            if (durationMs > 0) {
                urlBuilder.addQueryParameter("duration", (durationMs / 1000L).toString())
            }

            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", USER_AGENT)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body?.string() ?: return@withContext null
                val dto = gson.fromJson(body, LrcLibRecordDto::class.java)
                dto.toCandidate(targetDurationMs = durationMs, exactBonus = 30)
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun searchCandidates(
        query: String = "",
        trackName: String = "",
        artistName: String = "",
        targetDurationMs: Long = 0L
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        try {
            val urlBuilder = "$BASE_URL/search".toHttpUrl().newBuilder()
            if (query.isNotBlank()) {
                urlBuilder.addQueryParameter("q", query)
            } else {
                if (trackName.isNotBlank()) urlBuilder.addQueryParameter("track_name", trackName)
                if (artistName.isNotBlank()) urlBuilder.addQueryParameter("artist_name", artistName)
            }

            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", USER_AGENT)
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext emptyList()
                val body = resp.body?.string() ?: return@withContext emptyList()
                val type = object : TypeToken<List<LrcLibRecordDto>>() {}.type
                val list: List<LrcLibRecordDto> = gson.fromJson(body, type) ?: emptyList()
                list.mapNotNull { it.toCandidate(targetDurationMs) }
                    .filter { it.bestLyricsText.isNotBlank() }
                    .sortedByDescending { it.matchScore }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun LrcLibRecordDto.toCandidate(
        targetDurationMs: Long,
        exactBonus: Int = 0
    ): LyricsCandidate? {
        if (syncedLyrics.isNullOrBlank() && plainLyrics.isNullOrBlank()) return null

        val syncedBonus = if (!syncedLyrics.isNullOrBlank()) 40 else 10
        val durationBonus = if (targetDurationMs > 0 && duration > 0.0) {
            val diffSec = abs((targetDurationMs / 1000.0) - duration)
            when {
                diffSec <= 2.0 -> 30
                diffSec <= 5.0 -> 20
                diffSec <= 12.0 -> 10
                else -> 0
            }
        } else 10

        return LyricsCandidate(
            id = id.toString(),
            trackName = trackName.orEmpty(),
            artistName = artistName.orEmpty(),
            albumName = albumName.orEmpty(),
            durationSec = duration,
            syncedLyrics = syncedLyrics,
            plainLyrics = plainLyrics,
            instrumental = instrumental,
            providerName = "LRCLIB",
            matchScore = (syncedBonus + durationBonus + exactBonus).coerceAtMost(100)
        )
    }

    private data class LrcLibRecordDto(
        @SerializedName("id") val id: Long = 0L,
        @SerializedName("trackName") val trackName: String? = null,
        @SerializedName("artistName") val artistName: String? = null,
        @SerializedName("albumName") val albumName: String? = null,
        @SerializedName("duration") val duration: Double = 0.0,
        @SerializedName("instrumental") val instrumental: Boolean = false,
        @SerializedName("plainLyrics") val plainLyrics: String? = null,
        @SerializedName("syncedLyrics") val syncedLyrics: String? = null
    )
}
