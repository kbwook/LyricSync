package com.lyricsync.player.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import com.lyricsync.player.LyricSyncApp
import com.lyricsync.player.MainActivity
import com.lyricsync.player.data.MediaLibraryRepository
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.lyrics.LrcParser
import com.lyricsync.player.widget.LyricSyncWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 실시간 DSP 프로세서 및 오디오 시각화 스펙트럼 Flow를 서비스와 UI 간에 공유하는 홀더.
 */
@OptIn(UnstableApi::class)
object DspEngineHolder {
    private val _spectrumFlow = MutableStateFlow(FloatArray(FftSpectrumAnalyzer.BAND_COUNT))
    val spectrumFlow: StateFlow<FloatArray> = _spectrumFlow.asStateFlow()

    val processor: DspAudioProcessor = DspAudioProcessor().apply {
        onSpectrumUpdated = { bands -> _spectrumFlow.value = bands }
    }

    fun applySettings(settings: DspSettings) {
        processor.updateSettings(settings)
    }

    fun getSettings(): DspSettings = processor.currentSettings()

    fun setVisualizerEnabled(enabled: Boolean) {
        processor.visualizerEnabled = enabled
        if (!enabled) {
            _spectrumFlow.value = FloatArray(FftSpectrumAnalyzer.BAND_COUNT)
        }
    }
}

/**
 * UI(PlayerViewModel)에서 불러온 최신 싱크 가사를 백그라운드 재생 서비스(Android Auto)와 공유하는 브리지.
 */
object PlaybackLyricsBridge {
    @Volatile
    private var currentTrackId: Long = -1L

    @Volatile
    private var currentDocument: LyricsDocument? = null

    fun publish(trackId: Long, document: LyricsDocument) {
        currentTrackId = trackId
        currentDocument = document
    }

    fun getForTrack(trackId: Long): LyricsDocument? {
        return if (currentTrackId == trackId) currentDocument else null
    }
}

/**
 * Media3 MediaLibraryService 기반 백그라운드 오디오 재생 서비스.
 * - 알림/잠금화면/헤드셋 AVRCP 제어
 * - Android Auto 브라우즈 트리(전체 곡/폴더/앨범/아티스트), 컨텍스트 대기열 재생, 음성 검색
 * - Android Auto 차량 화면 실시간 한 줄 싱크 가사 메타데이터 동기화
 * - 홈 화면 위젯 실시간 상태 동기화 및 제어 액션 처리
 */
@OptIn(UnstableApi::class)
class LyricSyncPlaybackService : MediaLibraryService() {

    companion object {
        const val ACTION_PLAY_PAUSE = "com.lyricsync.player.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.lyricsync.player.ACTION_NEXT"
        const val ACTION_PREV = "com.lyricsync.player.ACTION_PREV"

        private const val ROOT_ID = "lyricsync_root"
        private const val NODE_ALL_SONGS = "node_songs"
        private const val NODE_FOLDERS = "node_folders"
        private const val NODE_ALBUMS = "node_albums"
        private const val NODE_ARTISTS = "node_artists"

        fun parseTrackId(mediaId: String?): Long? {
            if (mediaId.isNullOrBlank()) return null
            return mediaId.substringAfterLast('|').toLongOrNull()
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null

    private var activeTrackId: Long = -1L
    private var activeBaseArtist: String = ""
    private var activeLyricsDoc: LyricsDocument? = null
    private var lastInjectedLyricLine: String? = null
    private var lyricTickerJob: Job? = null

    override fun onCreate() {
        super.onCreate()

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(DspEngineHolder.processor))
                    .build()
            }
        }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        player.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                syncWidget(player)
                if (isPlaying) {
                    startAutoLyricTicker()
                } else {
                    lyricTickerJob?.cancel()
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncWidget(player)
                onTrackChangedForAutoLyrics(mediaItem)
            }
        })
        exoPlayer = player

        val sessionIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            sessionIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        mediaLibrarySession = MediaLibrarySession.Builder(
            this,
            player,
            AutoLibraryCallback()
        )
            .setSessionActivity(pendingIntent)
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val player = exoPlayer
        when (intent?.action) {
            ACTION_PLAY_PAUSE -> {
                if (player != null) {
                    if (player.isPlaying) player.pause() else player.play()
                    syncWidget(player)
                }
            }
            ACTION_NEXT -> {
                player?.seekToNextMediaItem()
            }
            ACTION_PREV -> {
                player?.seekToPreviousMediaItem()
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun syncWidget(player: ExoPlayer) {
        val meta = player.currentMediaItem?.mediaMetadata
        val title = meta?.title?.toString().orEmpty()
        val artist = activeBaseArtist.ifBlank { meta?.artist?.toString().orEmpty() }
        LyricSyncWidgetProvider.updateAllWidgets(this, title, artist, player.isPlaying)
    }

    private fun onTrackChangedForAutoLyrics(mediaItem: MediaItem?) {
        val trackId = parseTrackId(mediaItem?.mediaId) ?: -1L
        activeTrackId = trackId
        val rawArtist = mediaItem?.mediaMetadata?.artist?.toString().orEmpty()
        activeBaseArtist = if (rawArtist.startsWith("♪ ")) activeBaseArtist else rawArtist
        activeLyricsDoc = PlaybackLyricsBridge.getForTrack(trackId)
        lastInjectedLyricLine = null

        if (trackId <= 0L) return

        // UI가 닫혀 있거나 Android Auto에서 직접 곡을 고른 경우 로컬/캐시/태그 가사를 서비스에서 바로 로드
        serviceScope.launch {
            if (activeLyricsDoc != null && activeTrackId == trackId) return@launch
            val container = (application as LyricSyncApp).container
            val track = loadFilteredTracks().find { it.id == trackId } ?: return@launch
            if (activeTrackId == trackId && activeBaseArtist.isBlank()) {
                activeBaseArtist = track.artist
            }
            val loaded = runCatching {
                container.lyricsRepository.loadLyricsForTrack(track, allowOnlineAutoFetch = false)
            }.getOrNull()
            if (loaded != null && activeTrackId == trackId) {
                activeLyricsDoc = loaded.document
            }
        }
    }

    private fun startAutoLyricTicker() {
        lyricTickerJob?.cancel()
        lyricTickerJob = mainScope.launch {
            val container = (application as LyricSyncApp).container
            while (isActive) {
                val player = exoPlayer
                if (player != null && player.isPlaying) {
                    val trackId = activeTrackId
                    val bridged = PlaybackLyricsBridge.getForTrack(trackId)
                    if (bridged != null) {
                        activeLyricsDoc = bridged
                    }
                    val enabled = container.libraryPreferences.isAndroidAutoLyricsEnabled()
                    val doc = activeLyricsDoc
                    if (enabled && doc != null && doc.isSynced && !doc.isEmpty) {
                        val lineIdx = LrcParser.findActiveLineIndex(doc.lines, player.currentPosition, doc.offsetMs)
                        val lyricText = doc.lines.getOrNull(lineIdx)?.text?.trim().orEmpty()
                        if (lyricText.isNotBlank() && lyricText != lastInjectedLyricLine) {
                            updateCurrentItemLyricMetadata(player, "♪ $lyricText")
                            lastInjectedLyricLine = lyricText
                        }
                    } else if (!enabled && lastInjectedLyricLine != null) {
                        restoreCurrentItemBaseMetadata(player)
                        lastInjectedLyricLine = null
                    }
                }
                delay(450L)
            }
        }
    }

    private fun updateCurrentItemLyricMetadata(player: ExoPlayer, lyricDisplay: String) {
        val idx = player.currentMediaItemIndex
        if (idx < 0 || idx >= player.mediaItemCount) return
        val current = player.getMediaItemAt(idx)
        val updatedMeta = current.mediaMetadata.buildUpon()
            .setArtist(lyricDisplay)
            .setSubtitle(lyricDisplay)
            .build()
        val updatedItem = current.buildUpon()
            .setMediaMetadata(updatedMeta)
            .build()
        runCatching { player.replaceMediaItem(idx, updatedItem) }
    }

    private fun restoreCurrentItemBaseMetadata(player: ExoPlayer) {
        val idx = player.currentMediaItemIndex
        if (idx < 0 || idx >= player.mediaItemCount) return
        val current = player.getMediaItemAt(idx)
        val updatedMeta = current.mediaMetadata.buildUpon()
            .setArtist(activeBaseArtist)
            .setSubtitle(null)
            .build()
        val updatedItem = current.buildUpon()
            .setMediaMetadata(updatedMeta)
            .build()
        runCatching { player.replaceMediaItem(idx, updatedItem) }
    }

    private suspend fun loadFilteredTracks(): List<AudioTrack> {
        val container = (application as LyricSyncApp).container
        val raw = runCatching { container.mediaLibraryRepository.loadAllTracks() }.getOrDefault(emptyList())
        val excluded = container.libraryPreferences.getExcludedFolders()
        val excludeRec = container.libraryPreferences.isAutoExcludeRecordings()
        return raw.filter { track ->
            val trackDir = track.folderPath.replace('\\', '/').trimEnd('/')
            val inExcludedFolder = trackDir.isNotBlank() && excluded.any { ex ->
                val normEx = ex.replace('\\', '/').trimEnd('/')
                trackDir == normEx || trackDir.startsWith("$normEx/")
            }
            val isRecording = excludeRec && MediaLibraryRepository.isVoiceRecordingPath(track.folderPath)
            !inExcludedFolder && !isRecording
        }.map { track ->
            val cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
            if (cachedArt != null) track.copy(albumArtUri = cachedArt) else track
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
        lyricTickerJob?.cancel()
        mainScope.cancel()
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        exoPlayer = null
        super.onDestroy()
    }

    /**
     * Android Auto 브라우즈 트리, 컨텍스트 재생 대기열 복원, 음성 검색 콜백.
     */
    private inner class AutoLibraryCallback : MediaLibrarySession.Callback {

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<MediaItem>> {
            val rootItem = browsableItem(ROOT_ID, "LyricSync")
            return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
        }

        override fun onGetItem(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            mediaId: String
        ): ListenableFuture<LibraryResult<MediaItem>> {
            when (mediaId) {
                ROOT_ID -> return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(ROOT_ID, "LyricSync"), null))
                NODE_ALL_SONGS -> return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(NODE_ALL_SONGS, "전체 곡"), null))
                NODE_FOLDERS -> return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(NODE_FOLDERS, "폴더"), null))
                NODE_ALBUMS -> return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(NODE_ALBUMS, "앨범"), null))
                NODE_ARTISTS -> return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(NODE_ARTISTS, "아티스트"), null))
            }
            if ((mediaId.startsWith("folder:") || mediaId.startsWith("album:") || mediaId.startsWith("artist:")) && '|' !in mediaId) {
                val label = mediaId.substringAfter(':')
                return Futures.immediateFuture(LibraryResult.ofItem(browsableItem(mediaId, label), null))
            }

            val future = SettableFuture.create<LibraryResult<MediaItem>>()
            serviceScope.launch {
                val trackId = parseTrackId(mediaId)
                val track = if (trackId != null) loadFilteredTracks().find { it.id == trackId } else null
                if (track != null) {
                    future.set(LibraryResult.ofItem(track.toMediaItem(mediaId), null))
                } else {
                    future.set(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                }
            }
            return future
        }

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            if (parentId == ROOT_ID) {
                val rootChildren = ImmutableList.of(
                    browsableItem(NODE_ALL_SONGS, "전체 곡"),
                    browsableItem(NODE_FOLDERS, "폴더"),
                    browsableItem(NODE_ALBUMS, "앨범"),
                    browsableItem(NODE_ARTISTS, "아티스트")
                )
                return Futures.immediateFuture(LibraryResult.ofItemList(rootChildren, params))
            }

            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val tracks = loadFilteredTracks()
                val items: List<MediaItem> = when {
                    parentId == NODE_ALL_SONGS -> tracks.take(200).map { it.toMediaItem("song|${it.id}") }
                    parentId == NODE_FOLDERS -> tracks.groupBy { it.folderName }
                        .entries.sortedBy { it.key }
                        .map { (folder, list) ->
                            browsableItem("folder:$folder", folder, subtitle = "${list.size}곡")
                        }
                    parentId == NODE_ALBUMS -> tracks.groupBy { it.album.ifBlank { "알 수 없는 앨범" } }
                        .entries.sortedBy { it.key }
                        .map { (album, list) ->
                            browsableItem(
                                id = "album:$album",
                                title = album,
                                subtitle = "${list.firstOrNull()?.artist.orEmpty()} · ${list.size}곡",
                                artworkUri = list.firstOrNull { it.albumArtUri != null }?.albumArtUri
                            )
                        }
                    parentId == NODE_ARTISTS -> tracks.groupBy { it.artist.ifBlank { "알 수 없는 아티스트" } }
                        .entries.sortedBy { it.key }
                        .map { (artist, list) ->
                            browsableItem(
                                id = "artist:$artist",
                                title = artist,
                                subtitle = "${list.size}곡",
                                artworkUri = list.firstOrNull { it.albumArtUri != null }?.albumArtUri
                            )
                        }
                    parentId.startsWith("folder:") -> {
                        val name = parentId.removePrefix("folder:")
                        tracks.filter { it.folderName == name }.map { it.toMediaItem("folder:$name|${it.id}") }
                    }
                    parentId.startsWith("album:") -> {
                        val name = parentId.removePrefix("album:")
                        tracks.filter { it.album.ifBlank { "알 수 없는 앨범" } == name }
                            .map { it.toMediaItem("album:$name|${it.id}") }
                    }
                    parentId.startsWith("artist:") -> {
                        val name = parentId.removePrefix("artist:")
                        tracks.filter { it.artist.ifBlank { "알 수 없는 아티스트" } == name }
                            .map { it.toMediaItem("artist:$name|${it.id}") }
                    }
                    else -> emptyList()
                }
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
            }
            return future
        }

        /**
         * Android Auto 등 외부 컨트롤러가 IPC로 전달한 MediaItem(localConfiguration 누락)의
         * 실제 contentUri와 메타데이터를 복원합니다.
         */
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>
        ): ListenableFuture<MutableList<MediaItem>> {
            if (mediaItems.all { it.localConfiguration != null }) {
                return Futures.immediateFuture(mediaItems)
            }
            val future = SettableFuture.create<MutableList<MediaItem>>()
            serviceScope.launch {
                val trackMap = loadFilteredTracks().associateBy { it.id }
                val resolved = mediaItems.mapNotNull { item ->
                    if (item.localConfiguration != null) {
                        item
                    } else {
                        val id = parseTrackId(item.mediaId)
                        trackMap[id]?.toMediaItem(item.mediaId)
                    }
                }.toMutableList()
                future.set(resolved)
            }
            return future
        }

        /**
         * Android Auto에서 폴더/앨범/아티스트/전체 곡 항목을 선택했을 때
         * 해당 목록 전체를 대기열로 구성하고 선택한 곡 인덱스부터 바로 재생합니다.
         */
        override fun onSetMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
            startIndex: Int,
            startPositionMs: Long
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            if (mediaItems.isEmpty() || mediaItems.all { it.localConfiguration != null }) {
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
                )
            }

            val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
            serviceScope.launch {
                val tracks = loadFilteredTracks()
                if (mediaItems.size == 1 && mediaItems[0].localConfiguration == null) {
                    val requestedId = mediaItems[0].mediaId
                    val targetTrackId = parseTrackId(requestedId)
                    val contextTracks: List<AudioTrack> = when {
                        requestedId.startsWith("folder:") && '|' in requestedId -> {
                            val folderName = requestedId.substringAfter("folder:").substringBeforeLast('|')
                            tracks.filter { it.folderName == folderName }
                        }
                        requestedId.startsWith("album:") && '|' in requestedId -> {
                            val albumName = requestedId.substringAfter("album:").substringBeforeLast('|')
                            tracks.filter { it.album.ifBlank { "알 수 없는 앨범" } == albumName }
                        }
                        requestedId.startsWith("artist:") && '|' in requestedId -> {
                            val artistName = requestedId.substringAfter("artist:").substringBeforeLast('|')
                            tracks.filter { it.artist.ifBlank { "알 수 없는 아티스트" } == artistName }
                        }
                        else -> tracks
                    }

                    val prefix = if ('|' in requestedId) requestedId.substringBeforeLast('|') else "song"
                    val resolvedQueue = contextTracks.map { it.toMediaItem("$prefix|${it.id}") }
                    val resolvedIndex = contextTracks.indexOfFirst { it.id == targetTrackId }

                    if (resolvedQueue.isNotEmpty() && resolvedIndex >= 0) {
                        future.set(
                            MediaSession.MediaItemsWithStartPosition(
                                resolvedQueue,
                                resolvedIndex,
                                startPositionMs.coerceAtLeast(0L)
                            )
                        )
                        return@launch
                    }

                    // 컨텍스트 매칭 실패 시 단곡 폴백
                    val single = tracks.find { it.id == targetTrackId }
                    if (single != null) {
                        future.set(
                            MediaSession.MediaItemsWithStartPosition(
                                listOf(single.toMediaItem(requestedId)),
                                0,
                                startPositionMs.coerceAtLeast(0L)
                            )
                        )
                        return@launch
                    }
                }

                // 다중 항목 복원 폴백
                val trackMap = tracks.associateBy { it.id }
                val resolved = mediaItems.mapNotNull { item ->
                    if (item.localConfiguration != null) item
                    else trackMap[parseTrackId(item.mediaId)]?.toMediaItem(item.mediaId)
                }
                val safeIndex = startIndex.coerceIn(0, (resolved.size - 1).coerceAtLeast(0))
                future.set(
                    MediaSession.MediaItemsWithStartPosition(
                        resolved,
                        safeIndex,
                        startPositionMs.coerceAtLeast(0L)
                    )
                )
            }
            return future
        }

        override fun onSearch(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<Void>> {
            serviceScope.launch {
                val tracks = loadFilteredTracks()
                val q = query.trim().lowercase()
                val count = tracks.count {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }
                session.notifySearchResultChanged(browser, query, count, params)
            }
            return Futures.immediateFuture(LibraryResult.ofVoid())
        }

        override fun onGetSearchResult(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            query: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
            val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
            serviceScope.launch {
                val tracks = loadFilteredTracks()
                val q = query.trim().lowercase()
                val matched = tracks.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }.take(50).map { it.toMediaItem("search|${it.id}") }
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(matched), params))
            }
            return future
        }

        private fun browsableItem(
            id: String,
            title: String,
            subtitle: String? = null,
            artworkUri: Uri? = null
        ): MediaItem {
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(title)
                .setIsBrowsable(true)
                .setIsPlayable(false)
            if (!subtitle.isNullOrBlank()) metaBuilder.setSubtitle(subtitle)
            if (artworkUri != null) metaBuilder.setArtworkUri(artworkUri)
            return MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }

        private fun AudioTrack.toMediaItem(customMediaId: String = id.toString()): MediaItem {
            return MediaItem.Builder()
                .setMediaId(customMediaId)
                .setUri(contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setArtist(artist)
                        .setAlbumTitle(album)
                        .setArtworkUri(albumArtUri)
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .build()
                )
                .build()
        }
    }
}
