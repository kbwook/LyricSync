package com.lyricsync.player.data.tag

import android.app.RecoverableSecurityException
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.TagWriteResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * JAudiotagger 기반 오디오 파일 태그 읽기/쓰기 매니저.
 * MP3(ID3v2 USLT), FLAC/OGG(Vorbis LYRICS), M4A(©lyr) 등의 태그에
 * 가사 및 기본 메타데이터(제목/가수/그룹/앨범 등)를 직접 임베딩합니다.
 */
class AudioTagManager(private val context: Context) {

    companion object {
        private val SUPPORTED_EXTENSIONS = setOf("mp3", "flac", "ogg", "m4a", "mp4", "wav", "wma", "aiff", "aif")
        private val REPLAYGAIN_REGEX = Regex("""([+-]?\d+(?:\.\d+)?)\s*dB""", RegexOption.IGNORE_CASE)

        init {
            // JAudiotagger 내부 verbose 로그 억제
            Logger.getLogger("org.jaudiotagger").level = Level.OFF
        }

        fun parseReplayGainString(raw: String?): Float? {
            if (raw.isNullOrBlank()) return null
            val match = REPLAYGAIN_REGEX.find(raw)
            val numStr = match?.groupValues?.get(1) ?: raw.trim()
            return numStr.toFloatOrNull()?.coerceIn(-18f, 18f)
        }
    }

    fun isFormatSupported(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_EXTENSIONS
    }

    /**
     * 오디오 파일 태그에서 임베디드 가사를 읽어옵니다.
     */
    suspend fun readEmbeddedLyrics(track: AudioTrack): String? = withContext(Dispatchers.IO) {
        val ext = track.displayName.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_EXTENSIONS) return@withContext null

        var tempFile: File? = null
        try {
            val fileToRead = resolveReadableFile(track, ext) { tempFile = it }
                ?: return@withContext null
            val audioFile = AudioFileIO.read(fileToRead)
            val lyrics = audioFile.tag?.getFirst(FieldKey.LYRICS)?.trim()
            lyrics?.takeIf { it.isNotBlank() }
        } catch (_: Exception) {
            null
        } finally {
            tempFile?.delete()
        }
    }

    /**
     * 오디오 파일 태그에서 ReplayGain(dB) 값을 파싱합니다.
     * 예: "-6.45 dB", "+1.20 dB" → Float
     */
    suspend fun readReplayGainDb(track: AudioTrack): Float? = withContext(Dispatchers.IO) {
        val ext = track.displayName.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_EXTENSIONS) return@withContext null

        var tempFile: File? = null
        try {
            val fileToRead = resolveReadableFile(track, ext) { tempFile = it }
                ?: return@withContext null
            val tag = AudioFileIO.read(fileToRead).tag ?: return@withContext null
            val candidateKeys = listOf(
                "REPLAYGAIN_TRACK_GAIN",
                "replaygain_track_gain",
                "REPLAYGAIN_ALBUM_GAIN",
                "replaygain_album_gain"
            )
            for (key in candidateKeys) {
                val raw = runCatching { tag.getFirst(key) }.getOrNull()
                val parsed = parseReplayGainString(raw)
                if (parsed != null) return@withContext parsed
            }
            // ID3v2 TXXX 프레임 검색 폴백
            val fields = tag.fields
            while (fields.hasNext()) {
                val field = fields.next()
                val str = field.toString()
                if (str.contains("REPLAYGAIN_TRACK_GAIN", ignoreCase = true)) {
                    val parsed = parseReplayGainString(str)
                    if (parsed != null) return@withContext parsed
                }
            }
            null
        } catch (_: Exception) {
            null
        } finally {
            tempFile?.delete()
        }
    }

    /**
     * Android 11+ 다중 오디오 파일 일괄 태그 쓰기 권한 요청 IntentSender 생성.
     */
    fun createBatchWriteRequest(tracks: List<AudioTrack>): android.content.IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        if (hasAllFilesAccess()) return null
        val uris = tracks.filter { isFormatSupported(it.displayName) }.map { it.contentUri }
        if (uris.isEmpty()) return null
        return MediaStore.createWriteRequest(context.contentResolver, uris).intentSender
    }

    /**
     * 오디오 파일 태그에 가사를 직접 임베딩합니다.
     */
    suspend fun embedLyricsToTag(track: AudioTrack, lyricsText: String): TagWriteResult =
        editTrackTags(track) { tag ->
            if (lyricsText.isBlank()) {
                tag.deleteField(FieldKey.LYRICS)
            } else {
                tag.setField(FieldKey.LYRICS, lyricsText)
            }
        }

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    /**
     * 오디오 파일 태그에 실제 앨범 자켓 이미지가 임베딩되어 있는지 확인합니다.
     */
    suspend fun hasEmbeddedArtwork(track: AudioTrack): Boolean = withContext(Dispatchers.IO) {
        val ext = track.displayName.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_EXTENSIONS) return@withContext false

        var tempFile: File? = null
        try {
            val fileToRead = resolveReadableFile(track, ext) { tempFile = it }
                ?: return@withContext false
            val tag = AudioFileIO.read(fileToRead).tag
            tag?.firstArtwork?.binaryData?.isNotEmpty() == true
        } catch (_: Exception) {
            false
        } finally {
            tempFile?.delete()
        }
    }

    /**
     * 로컬에 캐시된 고해상도 앨범 아트 파일 URI를 반환합니다 (없으면 null).
     */
    fun getCachedArtworkUri(trackId: Long): Uri? {
        val file = artworkCacheFile(trackId)
        return if (file.exists() && file.length() > 0L) Uri.fromFile(file) else null
    }

    private fun artworkCacheFile(trackId: Long): File {
        val dir = File(context.filesDir, "artwork_cache").apply { mkdirs() }
        return File(dir, "track_${trackId}.jpg")
    }

    /**
     * 온라인 앨범 아트를 다운로드해 로컬 캐시에 저장하고 URI를 반환합니다.
     */
    suspend fun downloadAndCacheArtwork(trackId: Long, url: String): Uri? = withContext(Dispatchers.IO) {
        val tmp = downloadArtworkToTempFile(url) ?: return@withContext null
        try {
            val dst = artworkCacheFile(trackId)
            tmp.copyTo(dst, overwrite = true)
            Uri.fromFile(dst)
        } catch (_: Exception) {
            null
        } finally {
            tmp.delete()
        }
    }

    /**
     * 추론 또는 인터넷 검색으로 획득한 기본 메타데이터(제목, 가수/그룹, 앨범 등) 및
     * 고해상도 온라인 앨범아트를 오디오 파일 태그에 직접 기록합니다.
     *
     * @param onlyFillMissing true이면 기존에 정상 입력된 태그는 보존하고 누락된 항목/자켓만 채웁니다.
     */
    suspend fun writeMetadataToTag(
        track: AudioTrack,
        candidate: MetadataCandidate,
        embedArtwork: Boolean = true,
        onlyFillMissing: Boolean = false
    ): TagWriteResult {
        var downloadedArtworkFile: File? = null
        if (embedArtwork && !candidate.artworkUrl.isNullOrBlank()) {
            downloadedArtworkFile = downloadArtworkToTempFile(candidate.artworkUrl)
            downloadedArtworkFile?.let { artFile ->
                runCatching { artFile.copyTo(artworkCacheFile(track.id), overwrite = true) }
            }
        }
        return try {
            editTrackTags(track) { tag ->
                fun isBlankOrUnknown(v: String?): Boolean {
                    val t = v?.trim().orEmpty()
                    return t.isBlank() ||
                        t.equals("<unknown>", ignoreCase = true) ||
                        t.equals("unknown", ignoreCase = true) ||
                        t == "알 수 없는 아티스트" ||
                        t == "알 수 없는 앨범"
                }

                if (candidate.title.isNotBlank()) {
                    val curTitle = runCatching { tag.getFirst(FieldKey.TITLE) }.getOrNull()
                    if (!onlyFillMissing || isBlankOrUnknown(curTitle)) {
                        tag.setField(FieldKey.TITLE, candidate.title)
                    }
                }
                if (candidate.artist.isNotBlank()) {
                    val curArtist = runCatching { tag.getFirst(FieldKey.ARTIST) }.getOrNull()
                    if (!onlyFillMissing || isBlankOrUnknown(curArtist)) {
                        tag.setField(FieldKey.ARTIST, candidate.artist)
                    }
                }
                if (candidate.album.isNotBlank()) {
                    val curAlbum = runCatching { tag.getFirst(FieldKey.ALBUM) }.getOrNull()
                    if (!onlyFillMissing || isBlankOrUnknown(curAlbum)) {
                        tag.setField(FieldKey.ALBUM, candidate.album)
                    }
                }
                if (candidate.albumArtist.isNotBlank()) {
                    val curAlbumArtist = runCatching { tag.getFirst(FieldKey.ALBUM_ARTIST) }.getOrNull()
                    if (!onlyFillMissing || isBlankOrUnknown(curAlbumArtist)) {
                        tag.setField(FieldKey.ALBUM_ARTIST, candidate.albumArtist)
                    }
                }
                if (candidate.year.isNotBlank()) {
                    val curYear = runCatching { tag.getFirst(FieldKey.YEAR) }.getOrNull()
                    if (!onlyFillMissing || curYear.isNullOrBlank()) {
                        tag.setField(FieldKey.YEAR, candidate.year)
                    }
                }
                if (candidate.genre.isNotBlank()) {
                    val curGenre = runCatching { tag.getFirst(FieldKey.GENRE) }.getOrNull()
                    if (!onlyFillMissing || curGenre.isNullOrBlank()) {
                        tag.setField(FieldKey.GENRE, candidate.genre)
                    }
                }
                if (candidate.trackNumber.isNotBlank()) {
                    val curTrack = runCatching { tag.getFirst(FieldKey.TRACK) }.getOrNull()
                    if (!onlyFillMissing || curTrack.isNullOrBlank()) {
                        tag.setField(FieldKey.TRACK, candidate.trackNumber)
                    }
                }
                downloadedArtworkFile?.let { artFile ->
                    val alreadyHasArt = tag.firstArtwork?.binaryData?.isNotEmpty() == true
                    if (!onlyFillMissing || !alreadyHasArt) {
                        runCatching {
                            val artwork = ArtworkFactory.createArtworkFromFile(artFile)
                            tag.deleteArtworkField()
                            tag.setField(artwork)
                        }
                    }
                }
            }
        } finally {
            downloadedArtworkFile?.delete()
        }
    }

    private suspend fun downloadArtworkToTempFile(url: String): File? = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "LyricSync/1.0")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val bytes = resp.body?.bytes() ?: return@withContext null
                if (bytes.isEmpty()) return@withContext null
                val tmp = File.createTempFile("lyricsync_art_", ".jpg", context.cacheDir)
                tmp.writeBytes(bytes)
                tmp
            }
        } catch (_: Exception) {
            null
        }
    }

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            true
        }
    }

    private suspend fun editTrackTags(
        track: AudioTrack,
        mutator: (org.jaudiotagger.tag.Tag) -> Unit
    ): TagWriteResult = withContext(Dispatchers.IO) {
        val ext = track.displayName.substringAfterLast('.', "").lowercase()
        if (ext !in SUPPORTED_EXTENSIONS) {
            return@withContext TagWriteResult.UnsupportedFormat(ext)
        }

        // 0. Android 11+ '모든 파일 접근 권한(MANAGE_EXTERNAL_STORAGE)'이 허용된 경우
        //    매번 뜨는 OS 확인 팝업 없이 원본 오디오 파일에 직접 안전하게 태그를 기록합니다.
        if (hasAllFilesAccess() && track.filePath.isNotBlank()) {
            val directFile = File(track.filePath)
            if (directFile.exists() && directFile.canRead()) {
                val tempDirect = File.createTempFile("lyricsync_direct_", ".$ext", context.cacheDir)
                try {
                    directFile.inputStream().use { input ->
                        tempDirect.outputStream().use { output -> input.copyTo(output) }
                    }
                    val audioFile = AudioFileIO.read(tempDirect)
                    val tag = audioFile.tagOrCreateAndSetDefault
                    mutator(tag)
                    audioFile.commit()

                    tempDirect.inputStream().use { input ->
                        directFile.outputStream().use { output -> input.copyTo(output) }
                    }
                    MediaScannerConnection.scanFile(
                        context,
                        arrayOf(track.filePath),
                        arrayOf(track.mimeType.ifBlank { null }),
                        null
                    )
                    return@withContext TagWriteResult.Success
                } catch (e: Exception) {
                    // 모든 파일 접근 권한이 있는데도 실패한 경우 OS 팝업을 띄우지 않고 오류만 반환
                    return@withContext TagWriteResult.Error("태그 직접 쓰기 실패: ${e.localizedMessage ?: e.javaClass.simpleName}")
                } finally {
                    tempDirect.delete()
                }
            }
        }

        // 1. Scoped Storage 폴백 (Android 11+ MediaStore.createWriteRequest)
        val tempFile = File.createTempFile("lyricsync_tag_", ".$ext", context.cacheDir)
        try {
            context.contentResolver.openInputStream(track.contentUri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext TagWriteResult.Error("오디오 파일을 열 수 없습니다.")

            val audioFile = AudioFileIO.read(tempFile)
            val tag = audioFile.tagOrCreateAndSetDefault
            mutator(tag)
            audioFile.commit()

            // 2. 수정된 임시 파일을 원본 ContentUri로 안전하게 반영
            context.contentResolver.openOutputStream(track.contentUri, "wt")?.use { output ->
                tempFile.inputStream().use { input -> input.copyTo(output) }
            } ?: return@withContext TagWriteResult.Error("오디오 파일에 쓸 수 없습니다.")

            // 3. MediaStore 재스캔 트리거
            if (track.filePath.isNotBlank()) {
                MediaScannerConnection.scanFile(
                    context,
                    arrayOf(track.filePath),
                    arrayOf(track.mimeType.ifBlank { null }),
                    null
                )
            }
            TagWriteResult.Success
        } catch (e: SecurityException) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val pendingIntent = MediaStore.createWriteRequest(
                    context.contentResolver,
                    listOf(track.contentUri)
                )
                TagWriteResult.RequiresWritePermission(pendingIntent.intentSender)
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && e is RecoverableSecurityException) {
                TagWriteResult.RequiresWritePermission(e.userAction.actionIntent.intentSender)
            } else {
                TagWriteResult.Error("파일 쓰기 권한이 없습니다: ${e.message}")
            }
        } catch (e: Exception) {
            TagWriteResult.Error("태그 저장 실패: ${e.localizedMessage ?: e.javaClass.simpleName}")
        } finally {
            tempFile.delete()
        }
    }

    private fun resolveReadableFile(track: AudioTrack, ext: String, onTempCreated: (File) -> Unit): File? {
        if (track.filePath.isNotBlank()) {
            val direct = File(track.filePath)
            if (direct.exists() && direct.canRead()) {
                return direct
            }
        }
        val tmp = File.createTempFile("lyricsync_read_", ".$ext", context.cacheDir)
        onTempCreated(tmp)
        context.contentResolver.openInputStream(track.contentUri)?.use { input ->
            tmp.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        return tmp
    }
}
