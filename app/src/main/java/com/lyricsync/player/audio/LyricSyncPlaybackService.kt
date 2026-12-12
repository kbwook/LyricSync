package com.lyricsync.player.audio

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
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
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.widget.LyricSyncWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
 * Media3 MediaLibraryService 기반 백그라운드 오디오 재생 서비스.
 * - 알림/잠금화면/헤드셋 AVRCP 제어
 * - Android Auto 브라우즈 트리(전체 곡/폴더/앨범/아티스트) 및 음성 검색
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
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null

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
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                syncWidget(player)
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
        val artist = meta?.artist?.toString().orEmpty()
        LyricSyncWidgetProvider.updateAllWidgets(this, title, artist, player.isPlaying)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onDestroy() {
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
     * Android Auto 브라우즈 트리 및 음성 검색 콜백.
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
                val repo = (application as LyricSyncApp).container.mediaLibraryRepository
                val tracks = runCatching { repo.loadAllTracks() }.getOrDefault(emptyList())
                val items: List<MediaItem> = when {
                    parentId == NODE_ALL_SONGS -> tracks.take(200).map { it.toMediaItem() }
                    parentId == NODE_FOLDERS -> tracks.groupBy { it.folderName }
                        .keys.sorted()
                        .map { folder -> browsableItem("folder:$folder", folder) }
                    parentId == NODE_ALBUMS -> tracks.groupBy { it.album.ifBlank { "알 수 없는 앨범" } }
                        .keys.sorted()
                        .map { album -> browsableItem("album:$album", album) }
                    parentId == NODE_ARTISTS -> tracks.groupBy { it.artist.ifBlank { "알 수 없는 아티스트" } }
                        .keys.sorted()
                        .map { artist -> browsableItem("artist:$artist", artist) }
                    parentId.startsWith("folder:") -> {
                        val name = parentId.removePrefix("folder:")
                        tracks.filter { it.folderName == name }.map { it.toMediaItem() }
                    }
                    parentId.startsWith("album:") -> {
                        val name = parentId.removePrefix("album:")
                        tracks.filter { it.album.ifBlank { "알 수 없는 앨범" } == name }.map { it.toMediaItem() }
                    }
                    parentId.startsWith("artist:") -> {
                        val name = parentId.removePrefix("artist:")
                        tracks.filter { it.artist.ifBlank { "알 수 없는 아티스트" } == name }.map { it.toMediaItem() }
                    }
                    else -> emptyList()
                }
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(items), params))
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
                val repo = (application as LyricSyncApp).container.mediaLibraryRepository
                val tracks = runCatching { repo.loadAllTracks() }.getOrDefault(emptyList())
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
                val repo = (application as LyricSyncApp).container.mediaLibraryRepository
                val tracks = runCatching { repo.loadAllTracks() }.getOrDefault(emptyList())
                val q = query.trim().lowercase()
                val matched = tracks.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.album.lowercase().contains(q)
                }.take(50).map { it.toMediaItem() }
                future.set(LibraryResult.ofItemList(ImmutableList.copyOf(matched), params))
            }
            return future
        }

        private fun browsableItem(id: String, title: String): MediaItem {
            return MediaItem.Builder()
                .setMediaId(id)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(title)
                        .setIsBrowsable(true)
                        .setIsPlayable(false)
                        .build()
                )
                .build()
        }

        private fun AudioTrack.toMediaItem(): MediaItem {
            return MediaItem.Builder()
                .setMediaId(id.toString())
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
