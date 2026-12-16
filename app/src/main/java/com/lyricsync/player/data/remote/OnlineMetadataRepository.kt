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
 * 오디오 파일의 태그를 정확하게 보완하기 위해
 * 1) 기존 임베디드/.lrc 가사 역추적 (Lyrics-First)
 * 2) 인터넷 공개 음악 DB (iTunes Search API + MusicBrainz API) 조회
 * 3) 저장 전 LRCLIB 가사·재생길이 교차 검증 (Cross-Validation)
 * 4) 파일명/폴더 휴리스틱 추론 (참고용)
 * 을 통합하여 신뢰도 순으로 추천 후보를 반환하는 리포지토리.
 */
class OnlineMetadataRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build(),
    private val gson: Gson = Gson(),
    private val lrcLibClient: LrcLibApiClient = LrcLibApiClient()
) {

    companion object {
        private val LRC_TAG_REGEX = Regex("""\[[^\]]*]""")

        /**
         * 임베디드 가사 또는 LRC 원문에서 역추적 검색에 적합한 대표 가사 구절을 추출합니다.
         */
        fun extractRepresentativeLyricQuery(rawLyrics: String?): String? {
            if (rawLyrics.isNullOrBlank()) return null
            val cleanLines = rawLyrics.lineSequence()
                .map { LRC_TAG_REGEX.replace(it, "").trim() }
                .filter { line ->
                    line.length in 8..50 &&
                        !line.startsWith("작사") &&
                        !line.startsWith("작곡") &&
                        !line.startsWith("편곡") &&
                        line.any { it.isLetterOrDigit() }
                }
                .distinct()
                .toList()
            if (cleanLines.isEmpty()) return null
            // 도입부 크레딧/허밍을 피하기 위해 초반~중반의 의미 있는 1~2줄 선택
            val startIdx = if (cleanLines.size >= 4) 1 else 0
            return cleanLines.drop(startIdx).take(2).joinToString(" ").take(70).trim().takeIf { it.length >= 8 }
        }
    }

    /**
     * 가사 역추적 + 온라인 DB 조회 + LRCLIB 교차 검증 + 파일명 추론 결과를 신뢰도 순으로 반환합니다.
     */
    suspend fun suggestMetadata(
        track: AudioTrack,
        customQuery: String? = null,
        existingLyricsText: String? = null
    ): List<MetadataCandidate> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MetadataCandidate>()

        // 0단계: 기존 임베디드/.lrc 가사가 있으면 가사 구절로 실제 곡을 먼저 역추적 (Lyrics-First)
        if (customQuery.isNullOrBlank() && !existingLyricsText.isNullOrBlank()) {
            val lyricPhrase = extractRepresentativeLyricQuery(existingLyricsText)
            if (!lyricPhrase.isNullOrBlank()) {
                val lrcHits = lrcLibClient.searchCandidates(
                    query = lyricPhrase,
                    targetDurationMs = track.durationMs
                ).take(3)
                for (hit in lrcHits) {
                    if (hit.trackName.isBlank() || hit.artistName.isBlank()) continue
                    val itunesEnrich = searchItunes("${hit.artistName} ${hit.trackName}", track.durationMs)
                        .firstOrNull()
                    results.add(
                        MetadataCandidate(
                            title = itunesEnrich?.title ?: hit.trackName,
                            artist = itunesEnrich?.artist ?: hit.artistName,
                            album = itunesEnrich?.album?.ifBlank { hit.albumName } ?: hit.albumName,
                            albumArtist = itunesEnrich?.albumArtist?.ifBlank { hit.artistName } ?: hit.artistName,
                            year = itunesEnrich?.year.orEmpty(),
                            genre = itunesEnrich?.genre.orEmpty(),
                            trackNumber = itunesEnrich?.trackNumber.orEmpty(),
                            durationMs = if (hit.durationSec > 0) (hit.durationSec * 1000.0).toLong() else (itunesEnrich?.durationMs ?: 0L),
                            artworkUrl = itunesEnrich?.artworkUrl,
                            source = MetadataSource.LYRICS_REVERSE_LOOKUP,
                            confidence = (85 + (hit.matchScore / 8)).coerceIn(85, 99),
                            lyricsVerified = true,
                            verifiedLyricsText = hit.bestLyricsText
                        )
                    )
                }
            }
        }

        // 1단계: 파일명·폴더 휴리스틱 추론 (참고용 후보, 일괄 자동 저장에는 미사용)
        val heuristic = FilenameMetadataParser.parse(track.displayName, track.folderPath)
        results.add(heuristic)

        // 2단계: 검색어 구성 (사용자 입력 우선 → 정제된 기존 유효 태그 → 추론된 가수+제목 → 파일명)
        val cleanTagArtist = FilenameMetadataParser.cleanArtistForSearch(track.artist)
        val cleanTagTitle = FilenameMetadataParser.cleanTitleForSearch(track.title)
        val hasValidTagArtist = cleanTagArtist.isNotBlank()
        val hasValidTagTitle = cleanTagTitle.isNotBlank() && !track.title.equals("<unknown>", ignoreCase = true)

        val tagQuery = if (hasValidTagTitle && hasValidTagArtist) {
            "$cleanTagArtist $cleanTagTitle"
        } else if (hasValidTagTitle) {
            cleanTagTitle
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

        // 사용자가 가사 구절을 직접 입력한 경우 LRCLIB에서도 동시 역추적
        if (!customQuery.isNullOrBlank()) {
            val lrcCustomHits = lrcLibClient.searchCandidates(
                query = customQuery.trim(),
                targetDurationMs = track.durationMs
            ).take(2)
            for (hit in lrcCustomHits) {
                if (hit.trackName.isBlank() || hit.artistName.isBlank()) continue
                val itunesEnrich = searchItunes("${hit.artistName} ${hit.trackName}", track.durationMs).firstOrNull()
                results.add(
                    MetadataCandidate(
                        title = itunesEnrich?.title ?: hit.trackName,
                        artist = itunesEnrich?.artist ?: hit.artistName,
                        album = itunesEnrich?.album?.ifBlank { hit.albumName } ?: hit.albumName,
                        albumArtist = itunesEnrich?.albumArtist?.ifBlank { hit.artistName } ?: hit.artistName,
                        year = itunesEnrich?.year.orEmpty(),
                        genre = itunesEnrich?.genre.orEmpty(),
                        trackNumber = itunesEnrich?.trackNumber.orEmpty(),
                        durationMs = if (hit.durationSec > 0) (hit.durationSec * 1000.0).toLong() else (itunesEnrich?.durationMs ?: 0L),
                        artworkUrl = itunesEnrich?.artworkUrl,
                        source = MetadataSource.LYRICS_REVERSE_LOOKUP,
                        confidence = (82 + (hit.matchScore / 8)).coerceIn(82, 98),
                        lyricsVerified = true,
                        verifiedLyricsText = hit.bestLyricsText
                    )
                )
            }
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

        // 5단계: 상위 온라인 후보에 대해 태그 저장 전 LRCLIB 가사·재생길이 교차 검증
        val deduped = results
            .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}|${it.album.lowercase()}" }
            .toMutableList()

        val topOnlineIndices = deduped.indices
            .filter { i ->
                val c = deduped[i]
                c.source != MetadataSource.FILENAME_HEURISTIC && !c.lyricsVerified
            }
            .sortedByDescending { deduped[it].confidence }
            .take(3)

        for (idx in topOnlineIndices) {
            val cand = deduped[idx]
            val lrcExact = lrcLibClient.getExactMatch(
                trackName = cand.title,
                artistName = cand.artist,
                albumName = cand.album,
                durationMs = track.durationMs
            )
            if (lrcExact != null && lrcExact.bestLyricsText.isNotBlank()) {
                val durationOk = track.durationMs <= 0L || lrcExact.durationSec <= 0.0 ||
                    abs((track.durationMs / 1000.0) - lrcExact.durationSec) <= 6.0
                if (durationOk) {
                    deduped[idx] = cand.copy(
                        lyricsVerified = true,
                        verifiedLyricsText = lrcExact.bestLyricsText,
                        confidence = (cand.confidence + 12).coerceAtMost(99)
                    )
                }
            }
        }

        deduped.sortedWith(
            compareByDescending<MetadataCandidate> { it.lyricsVerified }
                .thenByDescending { it.source != MetadataSource.FILENAME_HEURISTIC }
                .thenByDescending { it.confidence }
        )
    }

    /**
     * 온디바이스 Whisper AI가 음원 파형에서 직접 추출한 가사 조각을 이용해
     * LRCLIB + iTunes에서 실제 곡(제목·가수·앨범·자켓·전체 싱크 가사)을 식별합니다.
     */
    suspend fun identifyByExtractedLyrics(
        track: AudioTrack,
        extractedText: String
    ): List<MetadataCandidate> = withContext(Dispatchers.IO) {
        val cleaned = extractedText
            .replace(Regex("""\[[^\]]*]|\([^\)]*\)"""), " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        if (cleaned.length < 6) return@withContext emptyList()

        // 긴 전사 결과는 앞/중간 핵심 6~10단어 구절로 분할해 LRCLIB 검색 적중률 극대화
        val words = cleaned.split(' ').filter { it.isNotBlank() }
        val queries = buildList {
            add(cleaned.take(65))
            if (words.size >= 8) {
                add(words.take(6).joinToString(" "))
                add(words.drop(words.size / 3).take(6).joinToString(" "))
            }
        }.distinct()

        val found = mutableListOf<MetadataCandidate>()
        for (q in queries) {
            val lrcHits = lrcLibClient.searchCandidates(query = q, targetDurationMs = track.durationMs).take(3)
            for (hit in lrcHits) {
                if (hit.trackName.isBlank() || hit.artistName.isBlank()) continue
                val itunes = searchItunes("${hit.artistName} ${hit.trackName}", track.durationMs).firstOrNull()
                val durationBonus = if (track.durationMs > 0L && hit.durationSec > 0.0 &&
                    abs((track.durationMs / 1000.0) - hit.durationSec) <= 5.0
                ) 10 else 0
                found.add(
                    MetadataCandidate(
                        title = itunes?.title ?: hit.trackName,
                        artist = itunes?.artist ?: hit.artistName,
                        album = itunes?.album?.ifBlank { hit.albumName } ?: hit.albumName,
                        albumArtist = itunes?.albumArtist?.ifBlank { hit.artistName } ?: hit.artistName,
                        year = itunes?.year.orEmpty(),
                        genre = itunes?.genre.orEmpty(),
                        trackNumber = itunes?.trackNumber.orEmpty(),
                        durationMs = if (hit.durationSec > 0) (hit.durationSec * 1000.0).toLong() else (itunes?.durationMs ?: 0L),
                        artworkUrl = itunes?.artworkUrl,
                        source = MetadataSource.LYRICS_REVERSE_LOOKUP,
                        confidence = (82 + durationBonus).coerceAtMost(99),
                        lyricsVerified = true,
                        verifiedLyricsText = hit.bestLyricsText
                    )
                )
            }
            if (found.isNotEmpty()) break
        }

        // LRCLIB 매칭이 없더라도 iTunes 가사/제목 검색으로 2차 시도
        if (found.isEmpty()) {
            found.addAll(searchItunes(queries.first(), track.durationMs).take(3))
        }

        found
            .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
            .sortedByDescending { it.confidence }
    }

    /**
     * 재생 중 / 일괄 자동 태그 보완을 위해 오매칭 위험이 낮은 최상위 검증 온라인 후보만 선별합니다.
     * 단순 파일명 추론(FILENAME_HEURISTIC) 결과는 절대 반환하지 않습니다.
     */
    suspend fun findBestAutomaticMatch(
        track: AudioTrack,
        existingLyricsText: String? = null
    ): MetadataCandidate? {
        val candidates = suggestMetadata(track, existingLyricsText = existingLyricsText)
        val online = candidates.filter { it.source != MetadataSource.FILENAME_HEURISTIC }
        if (online.isEmpty()) return null

        // 가사 역추적 또는 LRCLIB 가사·길이 교차 검증 통과 후보는 최우선 신뢰
        online.firstOrNull { it.lyricsVerified && it.confidence >= 78 }?.let { return it }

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
                titleMatches && artistMatches -> cand.confidence >= 72
                titleMatches && durationClose -> cand.confidence >= 82
                else -> cand.confidence >= 92 && (titleMatches || artistMatches)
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
