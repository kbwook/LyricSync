package com.lyricsync.player.data.remote

import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.MetadataSource
import com.lyricsync.player.data.tag.FilenameMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/**
 * 오디오 파일에 제목/가수/그룹 등 기본 태그가 누락되었을 때
 * 1) 파일명/폴더 휴리스틱 추론 결과와
 * 2) 인터넷 공개 음악 DB (iTunes Search API + MusicBrainz API) 검색 결과를
 * 통합하여 추천 후보를 반환하는 리포지토리.
 */
class OnlineMetadataRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson()
) {

    /**
     * 트랙의 파일명/폴더 추론 + 인터넷 검색 후보를 신뢰도 순으로 반환합니다.
     */
    suspend fun suggestMetadata(
        track: AudioTrack,
        customQuery: String? = null
    ): List<MetadataCandidate> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MetadataCandidate>()

        // 1단계: 파일명·폴더 휴리스틱 추론
        val heuristic = FilenameMetadataParser.parse(track.displayName, track.folderPath)
        results.add(heuristic)

        // 2단계: 검색어 구성 (사용자 입력 우선 → 기존 유효 태그 → 추론된 가수+제목 → 파일명)
        val hasValidTagArtist = track.artist.isNotBlank() &&
            !track.artist.equals("<unknown>", ignoreCase = true) &&
            !track.artist.equals("unknown", ignoreCase = true) &&
            track.artist != "알 수 없는 아티스트"
        val hasValidTagTitle = track.title.isNotBlank() &&
            !track.title.equals("<unknown>", ignoreCase = true)

        val tagQuery = if (hasValidTagTitle && hasValidTagArtist) {
            "${track.artist.trim()} ${track.title.trim()}"
        } else {
            ""
        }

        val searchTerm = customQuery?.trim()?.takeIf { it.isNotBlank() }
            ?: tagQuery.ifBlank {
                listOf(heuristic.artist, heuristic.title)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                    .ifBlank { track.displayName.substringBeforeLast('.') }
            }

        // 3단계: iTunes Search API (K-Pop / 글로벌 곡 정확도 및 속도 우수)
        val itunesMatches = searchItunes(searchTerm, track.durationMs)
        results.addAll(itunesMatches)

        // 4단계: iTunes 결과가 적으면 MusicBrainz API 보조 조회
        if (itunesMatches.size < 3) {
            val mbTitle = if (hasValidTagTitle) track.title else heuristic.title.ifBlank { searchTerm }
            val mbArtist = if (hasValidTagArtist) track.artist else heuristic.artist
            results.addAll(searchMusicBrainz(mbTitle, mbArtist, track.durationMs))
        }

        results
            .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}|${it.album.lowercase()}|${it.source}" }
            .sortedByDescending { it.confidence }
    }

    /**
     * 재생 중 자동 태그·앨범아트 보완을 위해 오매칭 위험이 낮은 최상위 온라인 후보를 선별합니다.
     */
    suspend fun findBestAutomaticMatch(track: AudioTrack): MetadataCandidate? {
        val candidates = suggestMetadata(track)
        val online = candidates.filter { it.source != MetadataSource.FILENAME_HEURISTIC }
        if (online.isEmpty()) return null

        val heuristic = FilenameMetadataParser.parse(track.displayName, track.folderPath)
        val refTitle = normalizeForMatch(
            track.title.takeIf { it.isNotBlank() && !it.equals("<unknown>", ignoreCase = true) }
                ?: heuristic.title
        )
        val refArtist = normalizeForMatch(
            track.artist.takeIf {
                it.isNotBlank() &&
                    !it.equals("<unknown>", ignoreCase = true) &&
                    it != "알 수 없는 아티스트"
            } ?: heuristic.artist
        )

        return online.firstOrNull { cand ->
            val candTitle = normalizeForMatch(cand.title)
            val candArtist = normalizeForMatch(cand.artist)
            val titleMatches = refTitle.isNotBlank() && (
                candTitle == refTitle ||
                    candTitle.contains(refTitle) ||
                    refTitle.contains(candTitle)
                )
            val artistMatches = refArtist.isNotBlank() && (
                candArtist == refArtist ||
                    candArtist.contains(refArtist) ||
                    refArtist.contains(candArtist)
                )
            val durationClose = track.durationMs > 0L && cand.durationMs > 0L &&
                abs(track.durationMs - cand.durationMs) <= 6_000L

            when {
                titleMatches && artistMatches -> cand.confidence >= 70
                titleMatches && durationClose -> cand.confidence >= 80
                else -> cand.confidence >= 90 && (titleMatches || artistMatches)
            }
        }
    }

    private fun normalizeForMatch(raw: String): String {
        return raw.lowercase()
            .replace(Regex("""\(.*?\)|\[.*?]"""), " ")
            .replace(Regex("""[^a-z0-9가-힣]"""), "")
    }

    private fun searchItunes(term: String, targetDurationMs: Long): List<MetadataCandidate> {
        return try {
            val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                .addQueryParameter("term", term)
                .addQueryParameter("entity", "song")
                .addQueryParameter("country", "KR")
                .addQueryParameter("limit", "8")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LyricSync/1.0 (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val parsed = gson.fromJson(body, ItunesSearchResponse::class.java)
                parsed.results.orEmpty().mapNotNull { item ->
                    val title = item.trackName?.trim().orEmpty()
                    val artist = item.artistName?.trim().orEmpty()
                    if (title.isBlank() || artist.isBlank()) return@mapNotNull null

                    val durationDiff = if (targetDurationMs > 0 && item.trackTimeMillis > 0) {
                        abs(targetDurationMs - item.trackTimeMillis)
                    } else Long.MAX_VALUE

                    val durationBonus = when {
                        durationDiff <= 2_500L -> 25
                        durationDiff <= 6_000L -> 15
                        durationDiff <= 15_000L -> 5
                        else -> 0
                    }

                    MetadataCandidate(
                        title = title,
                        artist = artist,
                        album = item.collectionName?.trim().orEmpty(),
                        albumArtist = artist,
                        year = item.releaseDate?.take(4).orEmpty(),
                        genre = item.primaryGenreName?.trim().orEmpty(),
                        trackNumber = item.trackNumber?.takeIf { it > 0 }?.toString().orEmpty(),
                        durationMs = item.trackTimeMillis,
                        artworkUrl = item.artworkUrl100?.replace("100x100bb", "600x600bb"),
                        source = MetadataSource.ITUNES_SEARCH,
                        confidence = (70 + durationBonus).coerceAtMost(99)
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun searchMusicBrainz(
        titleQuery: String,
        artistQuery: String,
        targetDurationMs: Long
    ): List<MetadataCandidate> {
        return try {
            val luceneQuery = buildString {
                append("recording:\"").append(titleQuery.replace("\"", "")).append("\"")
                if (artistQuery.isNotBlank()) {
                    append(" AND artist:\"").append(artistQuery.replace("\"", "")).append("\"")
                }
            }

            val url = "https://musicbrainz.org/ws/2/recording/".toHttpUrl().newBuilder()
                .addQueryParameter("query", luceneQuery)
                .addQueryParameter("fmt", "json")
                .addQueryParameter("limit", "6")
                .build()

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LyricSync/1.0 (https://github.com/lyricsync)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string() ?: return emptyList()
                val parsed = gson.fromJson(body, MusicBrainzResponse::class.java)
                parsed.recordings.orEmpty().mapNotNull { rec ->
                    val title = rec.title?.trim().orEmpty()
                    val artist = rec.artistCredit?.joinToString("") {
                        (it.name ?: it.artist?.name.orEmpty()) + it.joinphrase.orEmpty()
                    }?.trim().orEmpty()
                    if (title.isBlank() || artist.isBlank()) return@mapNotNull null

                    val firstRelease = rec.releases?.firstOrNull()
                    val durationMs = rec.length ?: 0L
                    val durationBonus = if (targetDurationMs > 0 && durationMs > 0 && abs(targetDurationMs - durationMs) <= 3_000L) 15 else 0

                    MetadataCandidate(
                        title = title,
                        artist = artist,
                        album = firstRelease?.title?.trim().orEmpty(),
                        albumArtist = artist,
                        year = firstRelease?.date?.take(4).orEmpty(),
                        durationMs = durationMs,
                        source = MetadataSource.MUSICBRAINZ,
                        confidence = ((rec.score ?: 60) * 0.75f + durationBonus).toInt().coerceIn(50, 95)
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private data class ItunesSearchResponse(
        @SerializedName("results") val results: List<ItunesItem>?
    )

    private data class ItunesItem(
        @SerializedName("trackName") val trackName: String?,
        @SerializedName("artistName") val artistName: String?,
        @SerializedName("collectionName") val collectionName: String?,
        @SerializedName("releaseDate") val releaseDate: String?,
        @SerializedName("primaryGenreName") val primaryGenreName: String?,
        @SerializedName("trackNumber") val trackNumber: Int?,
        @SerializedName("trackTimeMillis") val trackTimeMillis: Long = 0L,
        @SerializedName("artworkUrl100") val artworkUrl100: String?
    )

    private data class MusicBrainzResponse(
        @SerializedName("recordings") val recordings: List<MbRecording>?
    )

    private data class MbRecording(
        @SerializedName("title") val title: String?,
        @SerializedName("score") val score: Int?,
        @SerializedName("length") val length: Long?,
        @SerializedName("artist-credit") val artistCredit: List<MbArtistCredit>?,
        @SerializedName("releases") val releases: List<MbRelease>?
    )

    private data class MbArtistCredit(
        @SerializedName("name") val name: String?,
        @SerializedName("joinphrase") val joinphrase: String?,
        @SerializedName("artist") val artist: MbArtist?
    )

    private data class MbArtist(
        @SerializedName("name") val name: String?
    )

    private data class MbRelease(
        @SerializedName("title") val title: String?,
        @SerializedName("date") val date: String?
    )
}
