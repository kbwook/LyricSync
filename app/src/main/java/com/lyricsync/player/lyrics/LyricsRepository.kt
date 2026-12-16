package com.lyricsync.player.lyrics

import android.content.Context
import android.net.Uri
import com.lyricsync.player.data.db.CachedLyricsDao
import com.lyricsync.player.data.db.CachedLyricsEntity
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.LyricsCandidate
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.data.model.LyricsSource
import com.lyricsync.player.data.model.TagWriteResult
import com.lyricsync.player.data.remote.LrcLibApiClient
import com.lyricsync.player.data.tag.AudioTagManager
import com.lyricsync.player.data.tag.FilenameMetadataParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * DDMusic 스타일 다단계 가사 리졸버 & 오디오 태그 직접 임베딩 리포지토리.
 *
 * 우선순위:
 * 1. 오디오 파일 내부 임베디드 태그 (USLT / LYRICS / ©lyr)
 * 2. 로컬 캐시 DB (오프셋 포함)
 * 3. 같은 폴더의 동명 .lrc / .txt 파일
 * 4. 온라인 자동 탐색 (LRCLIB: 정확 매칭 → 검색 후보)
 */
class LyricsRepository(
    private val context: Context,
    private val tagManager: AudioTagManager,
    private val lrcLibClient: LrcLibApiClient,
    private val cachedLyricsDao: CachedLyricsDao
) {

    data class AutoLoadResult(
        val document: LyricsDocument,
        val candidates: List<LyricsCandidate> = emptyList(),
        val wasAutoFetchedOnline: Boolean = false,
        val matchedCandidate: LyricsCandidate? = null
    )

    suspend fun loadLyricsForTrack(
        track: AudioTrack,
        allowOnlineAutoFetch: Boolean = true
    ): AutoLoadResult = withContext(Dispatchers.IO) {
        val cached = cachedLyricsDao.getByTrackId(track.id)
        val savedOffset = cached?.offsetMs ?: 0L

        // 1. 오디오 파일 임베디드 태그 우선 확인
        val embedded = tagManager.readEmbeddedLyrics(track)
        if (!embedded.isNullOrBlank()) {
            return@withContext AutoLoadResult(
                document = LrcParser.parse(embedded, LyricsSource.EMBEDDED_TAG, savedOffset)
            )
        }

        // 2. 로컬 캐시 확인
        if (cached != null && cached.rawLyrics.isNotBlank()) {
            return@withContext AutoLoadResult(
                document = LrcParser.parse(cached.rawLyrics, LyricsSource.CACHED_DB, savedOffset)
            )
        }

        // 3. 동명 .lrc / .txt 파일 확인
        val sidecar = readSidecarLrcFile(track)
        if (!sidecar.isNullOrBlank()) {
            return@withContext AutoLoadResult(
                document = LrcParser.parse(sidecar, LyricsSource.LOCAL_LRC_FILE, savedOffset)
            )
        }

        // 4. 온라인 자동 탐색 (태그 누락 시 파일명 추론값으로 자동 검색)
        if (allowOnlineAutoFetch) {
            val candidates = searchOnlineCandidates(track)
            val best = candidates.firstOrNull()
            if (best != null && best.bestLyricsText.isNotBlank()) {
                val doc = LrcParser.parse(best.bestLyricsText, LyricsSource.ONLINE_LRCLIB, savedOffset)
                cachedLyricsDao.upsert(
                    CachedLyricsEntity(
                        trackId = track.id,
                        rawLyrics = best.bestLyricsText,
                        isSynced = doc.isSynced,
                        offsetMs = savedOffset
                    )
                )
                return@withContext AutoLoadResult(
                    document = doc,
                    candidates = candidates,
                    wasAutoFetchedOnline = true,
                    matchedCandidate = best
                )
            }
            return@withContext AutoLoadResult(
                document = LyricsDocument(emptyList(), "", false, LyricsSource.NONE),
                candidates = candidates
            )
        }

        AutoLoadResult(LyricsDocument(emptyList(), "", false, LyricsSource.NONE))
    }

    /**
     * 다중 가사 버전 검색 (원본 태그 → 정제 제목("02. " 등 노이즈 제거) → 제목 단독 → 파일명 추론).
     */
    suspend fun searchOnlineCandidates(
        track: AudioTrack,
        customTitle: String? = null,
        customArtist: String? = null
    ): List<LyricsCandidate> = withContext(Dispatchers.IO) {
        val heuristic = FilenameMetadataParser.parse(track.displayName, track.folderPath)

        val rawTitle = customTitle?.trim()?.takeIf { it.isNotBlank() }
            ?: if (track.isTitleLikeFilename) heuristic.title else track.title
        val rawArtist = customArtist?.trim()?.takeIf { it.isNotBlank() }
            ?: if (track.isArtistMissing) heuristic.artist else track.artist

        val cleanTitle = FilenameMetadataParser.cleanTitleForSearch(rawTitle)
        val cleanArtist = FilenameMetadataParser.cleanArtistForSearch(rawArtist)
        val album = if (track.isAlbumMissing) heuristic.album else track.album

        val results = mutableListOf<LyricsCandidate>()

        // 1단계: 정제된 제목 + 아티스트 정확 매칭 및 통합 검색
        val searchTitle = cleanTitle.ifBlank { rawTitle }
        val searchArtist = cleanArtist.ifBlank { rawArtist }

        if (searchTitle.isNotBlank() && searchArtist.isNotBlank()) {
            lrcLibClient.getExactMatch(searchTitle, searchArtist, album, track.durationMs)?.let { results.add(it) }
        }
        val primaryQuery = listOf(searchArtist, searchTitle).filter { it.isNotBlank() }.joinToString(" ")
        if (primaryQuery.isNotBlank()) {
            results.addAll(lrcLibClient.searchCandidates(query = primaryQuery, targetDurationMs = track.durationMs))
        }

        // 2단계: 아티스트 태그가 영문/한글 불일치거나 오염된 경우 정제 제목 단독 재검색
        if (results.isEmpty() && searchTitle.isNotBlank()) {
            results.addAll(lrcLibClient.searchCandidates(query = searchTitle, targetDurationMs = track.durationMs))
        }

        // 3단계: ID3 제목 자체가 잘못된 경우 파일명 휴리스틱 정제값으로 폴백 재검색
        if (results.isEmpty() && customTitle.isNullOrBlank()) {
            val hTitle = FilenameMetadataParser.cleanTitleForSearch(heuristic.title)
            val hArtist = FilenameMetadataParser.cleanArtistForSearch(heuristic.artist)
            val hQuery = listOf(hArtist, hTitle).filter { it.isNotBlank() }.joinToString(" ")
            if (hQuery.isNotBlank() && hQuery != primaryQuery) {
                results.addAll(lrcLibClient.searchCandidates(query = hQuery, targetDurationMs = track.durationMs))
            }
            if (results.isEmpty() && hTitle.isNotBlank() && hTitle != searchTitle) {
                results.addAll(lrcLibClient.searchCandidates(query = hTitle, targetDurationMs = track.durationMs))
            }
        }

        results
            .distinctBy { it.id }
            .sortedByDescending { it.matchScore }
    }

    /**
     * 가사를 오디오 파일 태그에 직접 임베딩하고 로컬 캐시에도 동기화합니다.
     */
    suspend fun saveAndEmbedLyrics(
        track: AudioTrack,
        rawLyrics: String,
        offsetMs: Long = 0L
    ): TagWriteResult = withContext(Dispatchers.IO) {
        val finalLrc = if (offsetMs != 0L) LrcParser.applyOffsetToLrc(rawLyrics, offsetMs) else rawLyrics
        val parsed = LrcParser.parse(finalLrc, LyricsSource.EMBEDDED_TAG, 0L)

        // 캐시 선반영 (쓰기 권한 대기 중에도 즉시 표시 가능)
        cachedLyricsDao.upsert(
            CachedLyricsEntity(
                trackId = track.id,
                rawLyrics = finalLrc,
                isSynced = parsed.isSynced,
                offsetMs = 0L
            )
        )

        // 오디오 파일 태그에 직접 임베딩
        tagManager.embedLyricsToTag(track, finalLrc)
    }

    suspend fun saveOffsetOnly(trackId: Long, rawLyrics: String, isSynced: Boolean, offsetMs: Long) {
        withContext(Dispatchers.IO) {
            val existing = cachedLyricsDao.getByTrackId(trackId)
            if (existing != null) {
                cachedLyricsDao.updateOffset(trackId, offsetMs)
            } else {
                cachedLyricsDao.upsert(
                    CachedLyricsEntity(
                        trackId = trackId,
                        rawLyrics = rawLyrics,
                        isSynced = isSynced,
                        offsetMs = offsetMs
                    )
                )
            }
        }
    }

    suspend fun clearLyrics(track: AudioTrack): TagWriteResult = withContext(Dispatchers.IO) {
        cachedLyricsDao.deleteByTrackId(track.id)
        tagManager.embedLyricsToTag(track, "")
    }

    suspend fun readLyricsFromUri(uri: Uri): String? = withContext(Dispatchers.IO) {
        try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    private fun readSidecarLrcFile(track: AudioTrack): String? {
        if (track.filePath.isBlank()) return null
        val audioFile = File(track.filePath)
        val base = audioFile.nameWithoutExtension
        val parent = audioFile.parentFile ?: return null
        for (ext in listOf("lrc", "LRC", "txt")) {
            val candidate = File(parent, "$base.$ext")
            if (candidate.exists() && candidate.canRead()) {
                return try {
                    candidate.readText(Charsets.UTF_8)
                } catch (_: Exception) {
                    null
                }
            }
        }
        return null
    }
}
