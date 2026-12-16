package com.lyricsync.player.ui

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentSender
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.lyricsync.player.BuildConfig
import com.lyricsync.player.LyricSyncApp
import com.lyricsync.player.audio.DspAudioProcessor
import com.lyricsync.player.audio.DspEngineHolder
import com.lyricsync.player.audio.LyricSyncPlaybackService
import com.lyricsync.player.audio.PlaybackLyricsBridge
import com.lyricsync.player.data.MediaLibraryRepository
import com.lyricsync.player.data.db.PlaylistEntity
import com.lyricsync.player.data.db.PlaylistTrackEntity
import com.lyricsync.player.data.db.ResumePositionEntity
import com.lyricsync.player.data.remote.AppUpdateInfo
import com.lyricsync.player.data.remote.UpdateCheckResult
import com.lyricsync.player.data.tag.FilenameMetadataParser
import com.lyricsync.player.data.model.AbRepeatState
import com.lyricsync.player.data.model.AudioOutputDevice
import com.lyricsync.player.data.model.AudioOutputType
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.BatchProgressState
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.data.model.LyricsCandidate
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.data.model.LyricsSource
import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.MetadataSource
import com.lyricsync.player.data.model.PlaybackTransitionSettings
import com.lyricsync.player.data.model.PlayerDisplayMode
import com.lyricsync.player.data.model.RepeatMode
import com.lyricsync.player.data.model.SleepTimerState
import com.lyricsync.player.data.model.TagWriteResult
import com.lyricsync.player.data.model.UserPlaylist
import com.lyricsync.player.data.playlist.M3uPlaylistCodec
import com.lyricsync.player.lyrics.LrcParser
import com.lyricsync.player.ui.theme.AppThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class LyricSyncUiState(
    val tracks: List<AudioTrack> = emptyList(),
    val isLoadingLibrary: Boolean = false,
    val searchQuery: String = "",

    // 라이브러리 탐색 상태 유지 (뒤로가기 시 원래 탭/폴더/앨범/아티스트/재생목록 복귀)
    val selectedLibraryTab: Int = 0,
    val selectedFolderPath: String? = null,
    val selectedAlbumName: String? = null,
    val selectedArtistName: String? = null,
    val selectedPlaylistId: Long? = null,

    // 폴더 제외 및 음성녹음 자동 제외 / 가사 자동 임베딩 / 폴더 보기 / 테마 / 모든 파일 접근 권한
    val excludedFolders: Set<String> = emptySet(),
    val autoExcludeRecordings: Boolean = true,
    val autoEmbedLyrics: Boolean = true,
    val flatFolderView: Boolean = false,
    val appThemeMode: AppThemeMode = AppThemeMode.OBSIDIAN_PRO,
    val playerDisplayMode: PlayerDisplayMode = PlayerDisplayMode.MIXED,
    val autoFetchMetadataAndArt: Boolean = true,
    val keepScreenOnWhilePlaying: Boolean = true,
    val androidAutoLyricsEnabled: Boolean = true,
    val hasAllFilesAccess: Boolean = false,

    val currentTrack: AudioTrack? = null,
    val queue: List<AudioTrack> = emptyList(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val playbackSpeed: Float = 1.0f,
    val playbackPitch: Float = 1.0f,
    val abRepeat: AbRepeatState = AbRepeatState(),

    // DDMusic 스타일 가사 상태
    val lyrics: LyricsDocument = LyricsDocument(emptyList(), "", false, LyricsSource.NONE),
    val isLoadingLyrics: Boolean = false,
    val lyricsCandidates: List<LyricsCandidate> = emptyList(),
    val isSearchingLyrics: Boolean = false,
    val lyricsFontSizeSp: Float = 18f,

    // 스마트 자동 태깅 상태
    val autoTagTargetTrack: AudioTrack? = null,
    val metadataCandidates: List<MetadataCandidate> = emptyList(),
    val isSearchingMetadata: Boolean = false,
    val extractedAudioLyricsPreview: String? = null,
    val batchProgress: BatchProgressState = BatchProgressState(),

    // 온디바이스 Whisper AI 가사 인식 모델 상태
    val isWhisperModelReady: Boolean = false,
    val whisperModelSizeMb: Int = 0,
    val isDownloadingWhisperModel: Boolean = false,
    val whisperDownloadProgress: Int = 0,
    val whisperStatusText: String? = null,

    // jetAudio+ 스타일 음장(DSP) & 출력 기기 프로파일 & 전환 설정
    val dspSettings: DspSettings = DspSettings(),
    val currentOutputDevice: AudioOutputDevice = AudioOutputDevice(
        profileKey = "speaker:default",
        displayName = "내장 스피커",
        deviceType = AudioOutputType.SPEAKER
    ),
    val autoSwitchProfileEnabled: Boolean = true,
    val separateBluetoothProfiles: Boolean = true,
    val transitionSettings: PlaybackTransitionSettings = PlaybackTransitionSettings(),

    // Phase 3: 플레이리스트, 슬립 타이머, 흔들기(Shake) 제어
    val playlists: List<UserPlaylist> = emptyList(),
    val sleepTimer: SleepTimerState = SleepTimerState(),
    val shakeToSkipEnabled: Boolean = false,
    val shakeSensitivity: Float = 0.5f,

    // GitHub 앱 업데이트 상태
    val isCheckingUpdate: Boolean = false,
    val availableUpdate: AppUpdateInfo? = null,
    val updateStatusText: String? = null,
    val isDownloadingUpdate: Boolean = false,
    val updateDownloadProgress: Int = 0,

    // 사용자 알림 메시지
    val statusMessage: String? = null
) {
    val missingTagCount: Int get() = tracks.count { it.hasMissingBasicTags }
}

sealed class PendingTagAction {
    data class EmbedLyrics(val track: AudioTrack, val rawLyrics: String, val offsetMs: Long) : PendingTagAction()
    data class ClearLyrics(val track: AudioTrack) : PendingTagAction()
    data class WriteMetadata(
        val track: AudioTrack,
        val candidate: MetadataCandidate,
        val autoFetchLyricsAfter: Boolean
    ) : PendingTagAction()
    data class BatchAutoTag(val tracks: List<AudioTrack>) : PendingTagAction()
}

class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val container = (application as LyricSyncApp).container
    private val _uiState = MutableStateFlow(LyricSyncUiState(dspSettings = DspEngineHolder.getSettings()))
    val uiState: StateFlow<LyricSyncUiState> = _uiState.asStateFlow()

    private val _writePermissionRequest = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)
    val writePermissionRequest: SharedFlow<IntentSender> = _writePermissionRequest.asSharedFlow()

    private val _installApkIntent = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
    val installApkIntent: SharedFlow<Intent> = _installApkIntent.asSharedFlow()

    private var mediaController: MediaController? = null
    private var pendingTagAction: PendingTagAction? = null
    private var fadeJob: Job? = null
    private var batchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var allRawTracks: List<AudioTrack> = emptyList()
    private val autoMetadataAttemptedIds = mutableSetOf<Long>()
    private val whisperAttemptedIds = mutableSetOf<Long>()

    init {
        _uiState.update {
            it.copy(
                excludedFolders = container.libraryPreferences.getExcludedFolders(),
                autoExcludeRecordings = container.libraryPreferences.isAutoExcludeRecordings(),
                autoEmbedLyrics = container.libraryPreferences.isAutoEmbedLyrics(),
                flatFolderView = container.libraryPreferences.isFlatFolderView(),
                appThemeMode = AppThemeMode.fromName(container.libraryPreferences.getAppThemeName()),
                playerDisplayMode = PlayerDisplayMode.fromName(container.libraryPreferences.getPlayerDisplayModeName()),
                autoSwitchProfileEnabled = container.libraryPreferences.isAutoSwitchOutputProfile(),
                autoFetchMetadataAndArt = container.libraryPreferences.isAutoFetchMetadataAndArt(),
                keepScreenOnWhilePlaying = container.libraryPreferences.isKeepScreenOnWhilePlaying(),
                androidAutoLyricsEnabled = container.libraryPreferences.isAndroidAutoLyricsEnabled(),
                hasAllFilesAccess = container.audioTagManager.hasAllFilesAccess(),
                isWhisperModelReady = container.whisperRecognizer.isModelReady(),
                whisperModelSizeMb = container.whisperRecognizer.getInstalledModelSizeMb()
            )
        }
        initOutputDeviceProfiles()
        connectMediaController()
        startPositionTicker()
        loadPlaylists()
        checkForAppUpdate(silent = true)
    }

    private fun initOutputDeviceProfiles() {
        val initialDevice = container.sfxProfileManager.detectCurrentOutputDevice()
        _uiState.update { it.copy(currentOutputDevice = initialDevice) }
        viewModelScope.launch {
            val saved = container.sfxProfileManager.loadProfile(initialDevice)
            DspEngineHolder.applySettings(saved)
            _uiState.update { it.copy(dspSettings = saved) }
        }

        container.sfxProfileManager.startMonitoring { newDevice ->
            val prevKey = _uiState.value.currentOutputDevice.profileKey
            _uiState.update { it.copy(currentOutputDevice = newDevice) }
            if (newDevice.profileKey != prevKey && _uiState.value.autoSwitchProfileEnabled) {
                viewModelScope.launch {
                    val loaded = container.sfxProfileManager.loadProfile(newDevice)
                        .copy(currentTrackReplayGainDb = _uiState.value.dspSettings.currentTrackReplayGainDb)
                    DspEngineHolder.applySettings(loaded)
                    _uiState.update { it.copy(dspSettings = loaded) }
                    showMessage("음장 프로파일 자동 전환: ${newDevice.displayName}")
                }
            }
        }
    }

    private fun connectMediaController() {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                val token = SessionToken(app, ComponentName(app, LyricSyncPlaybackService::class.java))
                val controller = MediaController.Builder(app, token).buildAsync().await()
                mediaController = controller
                controller.addListener(playerListener)
                syncFromController(controller)
            } catch (e: Exception) {
                showMessage("재생 서비스 연결 실패: ${e.localizedMessage}")
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                saveResumePositionIfLongTrack()
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val controller = mediaController ?: return
            val trackId = mediaItem?.mediaId?.substringAfterLast('|')?.toLongOrNull()
            val track = _uiState.value.tracks.find { it.id == trackId }
                ?: _uiState.value.queue.find { it.id == trackId }
                ?: allRawTracks.find { it.id == trackId }

            // "현재곡 재생 후 정지" 모드 또는 슬립 타이머(현재 곡 종료 후 정지) 처리
            if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
                (_uiState.value.repeatMode == RepeatMode.STOP_AFTER_CURRENT ||
                    _uiState.value.sleepTimer.stopAfterCurrentTrack)
            ) {
                controller.pause()
                controller.volume = 1.0f
                if (_uiState.value.sleepTimer.stopAfterCurrentTrack) {
                    _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
                    showMessage("슬립 타이머: 현재 곡 종료로 재생을 멈췄습니다.")
                }
            } else if (_uiState.value.transitionSettings.crossfadeSeconds > 0 && controller.isPlaying) {
                // 크로스페이드 설정 시 다음 트랙 진입 페이드 인
                rampVolume(controller, from = 0.08f, to = 1.0f, durationMs = 700L)
            } else {
                controller.volume = 1.0f
            }

            _uiState.update {
                it.copy(
                    currentTrack = track,
                    durationMs = track?.durationMs ?: controller.duration.coerceAtLeast(0L),
                    positionMs = 0L,
                    abRepeat = AbRepeatState(),
                    lyricsCandidates = emptyList()
                )
            }
            if (track != null) {
                loadLyricsForTrack(track)
                loadReplayGainForTrack(track)
                restoreResumePositionIfNeeded(track)
                autoEnrichTrackMetadataIfNeeded(track)
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            if (playbackState == Player.STATE_READY) {
                _uiState.update { it.copy(durationMs = controller.duration.coerceAtLeast(0L)) }
            }
        }
    }

    private fun syncFromController(controller: MediaController) {
        val currentId = controller.currentMediaItem?.mediaId?.substringAfterLast('|')?.toLongOrNull()
        val track = _uiState.value.tracks.find { it.id == currentId }
            ?: allRawTracks.find { it.id == currentId }
        _uiState.update {
            it.copy(
                currentTrack = track ?: it.currentTrack,
                isPlaying = controller.isPlaying,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.coerceAtLeast(0L)
            )
        }
    }

    private fun startPositionTicker() {
        viewModelScope.launch {
            while (isActive) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.coerceAtLeast(0L)
                    val ab = _uiState.value.abRepeat

                    if (ab.isActive && ab.pointBMs != null && ab.pointAMs != null && pos >= ab.pointBMs) {
                        controller.seekTo(ab.pointAMs)
                    } else {
                        _uiState.update { it.copy(positionMs = pos) }
                        // Crossfade 종료 구간 페이드 아웃 처리
                        val cfSec = _uiState.value.transitionSettings.crossfadeSeconds
                        if (cfSec > 0 && dur > cfSec * 2000L && fadeJob?.isActive != true) {
                            val remaining = dur - pos
                            val windowMs = cfSec * 1000L
                            if (remaining in 1..windowMs) {
                                controller.volume = (remaining.toFloat() / windowMs.toFloat()).coerceIn(0.05f, 1.0f)
                            } else if (controller.volume < 0.99f) {
                                controller.volume = 1.0f
                            }
                        }
                    }
                }
                delay(120L)
            }
        }
    }

    private fun rampVolume(
        controller: MediaController,
        from: Float,
        to: Float,
        durationMs: Long,
        onFinished: (() -> Unit)? = null
    ) {
        fadeJob?.cancel()
        fadeJob = viewModelScope.launch {
            val steps = 12
            val stepDelay = (durationMs / steps).coerceAtLeast(15L)
            for (i in 0..steps) {
                val fraction = i.toFloat() / steps.toFloat()
                controller.volume = (from + (to - from) * fraction).coerceIn(0f, 1f)
                delay(stepDelay)
            }
            onFinished?.invoke()
        }
    }

    fun loadLibrary() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLibrary = true) }
            val loaded = container.mediaLibraryRepository.loadAllTracks()
            allRawTracks = loaded.map { track ->
                val cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
                if (cachedArt != null) track.copy(albumArtUri = cachedArt) else track
            }
            applyLibraryFilters()
        }
    }

    private fun applyLibraryFilters() {
        val excluded = _uiState.value.excludedFolders
        val excludeRec = _uiState.value.autoExcludeRecordings
        val filtered = allRawTracks.filter { track ->
            val trackDir = track.folderPath.replace('\\', '/').trimEnd('/')
            val inExcludedFolder = trackDir.isNotBlank() && excluded.any { ex ->
                val normEx = ex.replace('\\', '/').trimEnd('/')
                trackDir == normEx || trackDir.startsWith("$normEx/")
            }
            val isRecording = excludeRec && MediaLibraryRepository.isVoiceRecordingPath(track.folderPath)
            !inExcludedFolder && !isRecording
        }
        val updatedCurrent = _uiState.value.currentTrack?.let { cur ->
            filtered.find { it.id == cur.id } ?: cur
        }
        _uiState.update {
            it.copy(
                tracks = filtered,
                currentTrack = updatedCurrent,
                isLoadingLibrary = false
            )
        }
    }

    fun selectLibraryTab(tabIndex: Int) {
        _uiState.update { it.copy(selectedLibraryTab = tabIndex) }
    }

    fun selectFolder(folderPath: String?) {
        _uiState.update { it.copy(selectedFolderPath = folderPath) }
    }

    fun selectAlbum(albumName: String?) {
        _uiState.update { it.copy(selectedAlbumName = albumName) }
    }

    fun selectArtist(artistName: String?) {
        _uiState.update { it.copy(selectedArtistName = artistName) }
    }

    fun selectPlaylist(playlistId: Long?) {
        _uiState.update { it.copy(selectedPlaylistId = playlistId) }
    }

    fun excludeFolder(folderPath: String) {
        excludeFolders(listOf(folderPath))
    }

    fun excludeFolders(folderPaths: Collection<String>) {
        val valid = folderPaths.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (valid.isEmpty()) return
        valid.forEach { container.libraryPreferences.addExcludedFolder(it) }
        val updated = container.libraryPreferences.getExcludedFolders()
        _uiState.update { state ->
            val curSel = state.selectedFolderPath
            val shouldReset = curSel != null && valid.any { ex ->
                curSel == ex || curSel.startsWith("$ex/")
            }
            state.copy(
                excludedFolders = updated,
                selectedFolderPath = if (shouldReset) null else curSel
            )
        }
        applyLibraryFilters()
        showMessage(
            if (valid.size == 1) "폴더를 라이브러리에서 제외했습니다."
            else "${valid.size}개 폴더를 라이브러리에서 제외했습니다."
        )
    }

    fun restoreExcludedFolder(folderPath: String) {
        container.libraryPreferences.removeExcludedFolder(folderPath)
        val updated = container.libraryPreferences.getExcludedFolders()
        _uiState.update { it.copy(excludedFolders = updated) }
        applyLibraryFilters()
        showMessage("제외된 폴더를 복원했습니다.")
    }

    fun setAutoExcludeRecordings(enabled: Boolean) {
        container.libraryPreferences.setAutoExcludeRecordings(enabled)
        _uiState.update { it.copy(autoExcludeRecordings = enabled) }
        applyLibraryFilters()
    }

    fun setAutoFetchMetadataAndArt(enabled: Boolean) {
        container.libraryPreferences.setAutoFetchMetadataAndArt(enabled)
        _uiState.update { it.copy(autoFetchMetadataAndArt = enabled) }
        if (enabled) {
            autoMetadataAttemptedIds.clear()
            _uiState.value.currentTrack?.let { autoEnrichTrackMetadataIfNeeded(it) }
        }
    }

    fun setKeepScreenOnWhilePlaying(enabled: Boolean) {
        container.libraryPreferences.setKeepScreenOnWhilePlaying(enabled)
        _uiState.update { it.copy(keepScreenOnWhilePlaying = enabled) }
    }

    fun setAndroidAutoLyricsEnabled(enabled: Boolean) {
        container.libraryPreferences.setAndroidAutoLyricsEnabled(enabled)
        _uiState.update { it.copy(androidAutoLyricsEnabled = enabled) }
    }

    // ==================== 온디바이스 Whisper AI 가사 인식 모델 ====================

    fun downloadWhisperModel() {
        if (_uiState.value.isDownloadingWhisperModel) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingWhisperModel = true,
                    whisperDownloadProgress = 0,
                    whisperStatusText = "온디바이스 AI 모델 다운로드 준비 중..."
                )
            }
            val ok = container.whisperRecognizer.downloadModel { pct, status ->
                _uiState.update {
                    it.copy(
                        whisperDownloadProgress = pct,
                        whisperStatusText = status
                    )
                }
            }
            val ready = container.whisperRecognizer.isModelReady()
            _uiState.update {
                it.copy(
                    isDownloadingWhisperModel = false,
                    isWhisperModelReady = ready,
                    whisperModelSizeMb = container.whisperRecognizer.getInstalledModelSizeMb(),
                    whisperStatusText = if (ok && ready) {
                        "온디바이스 AI 모델 준비 완료 (${container.whisperRecognizer.getInstalledModelSizeMb()}MB)"
                    } else {
                        "AI 모델 다운로드에 실패했습니다. 네트워크 상태를 확인 후 다시 시도해 주세요."
                    }
                )
            }
            if (ok && ready) {
                whisperAttemptedIds.clear()
                showMessage("온디바이스 AI 가사 인식 모델이 준비되었습니다.")
            }
        }
    }

    fun deleteWhisperModel() {
        viewModelScope.launch {
            container.whisperRecognizer.deleteModel()
            _uiState.update {
                it.copy(
                    isWhisperModelReady = false,
                    whisperModelSizeMb = 0,
                    whisperDownloadProgress = 0,
                    whisperStatusText = "온디바이스 AI 모델이 삭제되었습니다."
                )
            }
        }
    }

    /**
     * AutoTagDialog에서 사용자가 직접 '음원에서 AI 가사 추출로 곡 찾기'를 눌렀을 때 실행.
     */
    fun identifyAutoTagTrackFromAudio() {
        val track = _uiState.value.autoTagTargetTrack ?: return
        if (!container.whisperRecognizer.isModelReady()) {
            showMessage("먼저 환경 설정에서 온디바이스 AI 모델을 다운로드해 주세요.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSearchingMetadata = true,
                    extractedAudioLyricsPreview = "음원 보컬 구간에서 가사 추출 중..."
                )
            }
            val snippet = container.whisperRecognizer.extractLyricsSnippetFromAudio(track)
            if (snippet.isNullOrBlank()) {
                _uiState.update {
                    it.copy(
                        isSearchingMetadata = false,
                        extractedAudioLyricsPreview = "음원에서 가사를 인식하지 못했습니다. (반주가 강하거나 연주곡일 수 있습니다)"
                    )
                }
                return@launch
            }
            _uiState.update { it.copy(extractedAudioLyricsPreview = "추출된 가사: \"$snippet\"") }
            val matched = container.onlineMetadataRepository.identifyByExtractedLyrics(track, snippet)
            _uiState.update { state ->
                val merged = (matched + state.metadataCandidates)
                    .distinctBy { "${it.title.lowercase()}|${it.artist.lowercase()}" }
                state.copy(
                    metadataCandidates = merged,
                    isSearchingMetadata = false
                )
            }
            if (matched.isEmpty()) {
                showMessage("추출된 가사로 일치하는 곡을 찾지 못했습니다. 검색어를 살짝 다듬어 보세요.")
            }
        }
    }

    /**
     * 시퀀스 1 & 2 자동 폴백:
     * 태그/정제 제목으로도 가사를 찾지 못했을 때, 온디바이스 Whisper AI가 음원에서 가사 일부를 추출해
     * 곡을 식별하고 태그 + 전체 싱크 가사를 자동 업데이트합니다.
     */
    private fun fallbackIdentifyTrackByAudio(track: AudioTrack) {
        if (!container.whisperRecognizer.isModelReady()) return
        if (!whisperAttemptedIds.add(track.id)) return

        viewModelScope.launch {
            val snippet = container.whisperRecognizer.extractLyricsSnippetFromAudio(track) ?: return@launch
            val best = container.onlineMetadataRepository.identifyByExtractedLyrics(track, snippet)
                .firstOrNull { it.confidence >= 80 } ?: return@launch

            val canWriteSilently = container.audioTagManager.hasAllFilesAccess()
            var cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
            if (canWriteSilently) {
                val res = container.audioTagManager.writeMetadataToTag(
                    track = track,
                    candidate = best,
                    embedArtwork = true,
                    onlyFillMissing = false
                )
                if (res is TagWriteResult.Success) {
                    cachedArt = container.audioTagManager.getCachedArtworkUri(track.id) ?: cachedArt
                }
            } else if (!best.artworkUrl.isNullOrBlank()) {
                cachedArt = container.audioTagManager.downloadAndCacheArtwork(track.id, best.artworkUrl) ?: cachedArt
            }

            val updatedTrack = track.copy(
                title = best.title.ifBlank { track.title },
                artist = best.artist.ifBlank { track.artist },
                album = best.album.ifBlank { track.album },
                albumArtist = best.albumArtist.ifBlank { track.albumArtist },
                year = best.year.ifBlank { track.year },
                genre = best.genre.ifBlank { track.genre },
                albumArtUri = cachedArt ?: track.albumArtUri
            )
            allRawTracks = allRawTracks.map { if (it.id == updatedTrack.id) updatedTrack else it }
            _uiState.update { state ->
                state.copy(
                    tracks = state.tracks.map { if (it.id == updatedTrack.id) updatedTrack else it },
                    queue = state.queue.map { if (it.id == updatedTrack.id) updatedTrack else it },
                    currentTrack = if (state.currentTrack?.id == updatedTrack.id) updatedTrack else state.currentTrack
                )
            }

            val fullLyrics = best.verifiedLyricsText
            if (!fullLyrics.isNullOrBlank()) {
                val parsed = LrcParser.parse(fullLyrics, LyricsSource.ONLINE_LRCLIB, 0L)
                PlaybackLyricsBridge.publish(updatedTrack.id, parsed)
                if (_uiState.value.currentTrack?.id == updatedTrack.id) {
                    _uiState.update { it.copy(lyrics = parsed) }
                }
                embedLyricsToAudioTag(updatedTrack, fullLyrics, 0L, silentPermissionPrompt = true)
            }
        }
    }

    // ==================== GitHub 앱 업데이트 확인 및 설치 ====================

    fun checkForAppUpdate(silent: Boolean = false) {
        if (_uiState.value.isCheckingUpdate || _uiState.value.isDownloadingUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCheckingUpdate = true,
                    updateStatusText = if (silent) it.updateStatusText else "GitHub에서 최신 버전을 확인 중입니다..."
                )
            }
            val currentVersion = BuildConfig.VERSION_NAME
            when (val res = container.appUpdateChecker.checkForUpdate(currentVersion)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = res.info,
                            updateStatusText = "새 버전 v${res.info.latestVersion}을 사용할 수 있습니다!"
                        )
                    }
                    if (!silent) {
                        showMessage("새 버전 v${res.info.latestVersion}이 있습니다.")
                    }
                }
                is UpdateCheckResult.UpToDate -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            availableUpdate = null,
                            updateStatusText = if (silent) null else "현재 최신 버전(v${res.currentVersion})을 사용 중입니다."
                        )
                    }
                }
                is UpdateCheckResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isCheckingUpdate = false,
                            updateStatusText = if (silent) null else res.message
                        )
                    }
                }
            }
        }
    }

    fun downloadAndInstallUpdate() {
        val update = _uiState.value.availableUpdate ?: return
        if (_uiState.value.isDownloadingUpdate) return
        if (update.apkDownloadUrl.isNullOrBlank()) {
            showMessage("APK 다운로드 URL이 없습니다. GitHub 릴리즈 페이지를 이용해 주세요.")
            return
        }
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloadingUpdate = true,
                    updateDownloadProgress = 0,
                    updateStatusText = "v${update.latestVersion} APK 다운로드 중..."
                )
            }
            val apkFile = container.appUpdateChecker.downloadApk(getApplication(), update) { pct ->
                _uiState.update { it.copy(updateDownloadProgress = pct) }
            }
            if (apkFile != null) {
                val intent = container.appUpdateChecker.createInstallIntent(getApplication(), apkFile)
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateDownloadProgress = 100,
                        updateStatusText = "다운로드 완료 · 설치 화면을 실행합니다."
                    )
                }
                _installApkIntent.tryEmit(intent)
            } else {
                _uiState.update {
                    it.copy(
                        isDownloadingUpdate = false,
                        updateStatusText = "APK 다운로드에 실패했습니다. GitHub 릴리즈 페이지에서 직접 받아주세요."
                    )
                }
            }
        }
    }

    /**
     * 곡 재생 시 기본 태그(제목/가수/앨범) 또는 앨범 자켓 이미지가 누락되어 있으면
     * 백그라운드에서 온라인 검색으로 안전하게 보완하고, 권한이 허용된 경우 오디오 태그에 자동 임베딩합니다.
     */
    private fun autoEnrichTrackMetadataIfNeeded(track: AudioTrack) {
        if (!_uiState.value.autoFetchMetadataAndArt) return
        if (!container.audioTagManager.isFormatSupported(track.displayName)) return
        if (!autoMetadataAttemptedIds.add(track.id)) return

        viewModelScope.launch {
            val missingBasic = track.hasMissingBasicTags
            val hasEmbeddedArt = container.audioTagManager.hasEmbeddedArtwork(track)
            if (!missingBasic && hasEmbeddedArt) return@launch

            val existingLyrics = runCatching {
                container.lyricsRepository.loadLyricsForTrack(track, allowOnlineAutoFetch = false).document.rawText
            }.getOrNull()
            val best = container.onlineMetadataRepository.findBestAutomaticMatch(track, existingLyrics) ?: return@launch

            var cachedArtUri = container.audioTagManager.getCachedArtworkUri(track.id)
            val canWriteSilently = container.audioTagManager.hasAllFilesAccess()

            if (canWriteSilently) {
                val writeRes = container.audioTagManager.writeMetadataToTag(
                    track = track,
                    candidate = best,
                    embedArtwork = !hasEmbeddedArt,
                    onlyFillMissing = true
                )
                if (writeRes is TagWriteResult.Success) {
                    cachedArtUri = container.audioTagManager.getCachedArtworkUri(track.id) ?: cachedArtUri
                }
            } else if (!hasEmbeddedArt && !best.artworkUrl.isNullOrBlank()) {
                // OS 쓰기 팝업을 띄우지 않고 로컬 캐시에 자켓만 저장해 화면에 즉시 표시
                cachedArtUri = container.audioTagManager.downloadAndCacheArtwork(track.id, best.artworkUrl) ?: cachedArtUri
            }

            fun isUnknown(v: String): Boolean {
                val t = v.trim()
                return t.isBlank() ||
                    t.equals("<unknown>", ignoreCase = true) ||
                    t.equals("unknown", ignoreCase = true) ||
                    t == "알 수 없는 아티스트" ||
                    t == "알 수 없는 앨범"
            }

            val updatedTrack = track.copy(
                title = if (isUnknown(track.title) && best.title.isNotBlank()) best.title else track.title,
                artist = if (isUnknown(track.artist) && best.artist.isNotBlank()) best.artist else track.artist,
                album = if (isUnknown(track.album) && best.album.isNotBlank()) best.album else track.album,
                albumArtist = if (isUnknown(track.albumArtist) && best.albumArtist.isNotBlank()) best.albumArtist else track.albumArtist,
                year = track.year.ifBlank { best.year },
                genre = track.genre.ifBlank { best.genre },
                albumArtUri = cachedArtUri ?: track.albumArtUri
            )

            if (updatedTrack != track) {
                allRawTracks = allRawTracks.map { if (it.id == updatedTrack.id) updatedTrack else it }
                _uiState.update { state ->
                    state.copy(
                        tracks = state.tracks.map { if (it.id == updatedTrack.id) updatedTrack else it },
                        queue = state.queue.map { if (it.id == updatedTrack.id) updatedTrack else it },
                        currentTrack = if (state.currentTrack?.id == updatedTrack.id) updatedTrack else state.currentTrack
                    )
                }
                if (missingBasic && _uiState.value.currentTrack?.id == updatedTrack.id && _uiState.value.lyrics.isEmpty) {
                    loadLyricsForTrack(updatedTrack)
                }
            }
        }
    }

    fun setAutoEmbedLyrics(enabled: Boolean) {
        container.libraryPreferences.setAutoEmbedLyrics(enabled)
        _uiState.update { it.copy(autoEmbedLyrics = enabled) }
    }

    fun setFlatFolderView(enabled: Boolean) {
        container.libraryPreferences.setFlatFolderView(enabled)
        _uiState.update { it.copy(flatFolderView = enabled, selectedFolderPath = null) }
    }

    fun setAppThemeMode(mode: AppThemeMode) {
        container.libraryPreferences.setAppThemeName(mode.name)
        _uiState.update { it.copy(appThemeMode = mode) }
    }

    fun setPlayerDisplayMode(mode: PlayerDisplayMode) {
        container.libraryPreferences.setPlayerDisplayModeName(mode.name)
        _uiState.update { it.copy(playerDisplayMode = mode) }
    }

    fun cyclePlayerDisplayMode() {
        val entries = PlayerDisplayMode.entries
        val next = entries[(entries.indexOf(_uiState.value.playerDisplayMode) + 1) % entries.size]
        setPlayerDisplayMode(next)
        showMessage("화면 모드: ${next.displayName}")
    }

    fun refreshAllFilesAccess() {
        _uiState.update { it.copy(hasAllFilesAccess = container.audioTagManager.hasAllFilesAccess()) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun playTrackList(tracks: List<AudioTrack>, startIndex: Int) {
        val controller = mediaController ?: return
        if (tracks.isEmpty() || startIndex !in tracks.indices) return

        val target = tracks[startIndex]
        val currentMediaId = controller.currentMediaItem?.mediaId?.substringAfterLast('|')?.toLongOrNull()
        // 동일 곡을 다시 선택한 경우 처음부터 재시작하지 않고 현재 재생 상태 유지
        if (currentMediaId == target.id && _uiState.value.currentTrack?.id == target.id) {
            return
        }

        val mediaItems = tracks.map { track ->
            MediaItem.Builder()
                .setMediaId(track.id.toString())
                .setUri(track.contentUri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(track.albumArtUri)
                        .build()
                )
                .build()
        }

        _uiState.update {
            it.copy(
                queue = tracks,
                currentTrack = target,
                durationMs = target.durationMs,
                positionMs = 0L,
                abRepeat = AbRepeatState(),
                lyricsCandidates = emptyList()
            )
        }

        controller.volume = 1.0f
        controller.setMediaItems(mediaItems, startIndex, 0L)
        controller.prepare()
        controller.play()
        loadLyricsForTrack(target)
        loadReplayGainForTrack(target)
        restoreResumePositionIfNeeded(target)
    }

    fun togglePlayPause() {
        val controller = mediaController ?: return
        val useFade = _uiState.value.transitionSettings.fadeInOutEnabled
        if (controller.isPlaying) {
            if (useFade) {
                rampVolume(controller, from = controller.volume, to = 0f, durationMs = 220L) {
                    controller.pause()
                    controller.volume = 1.0f
                }
            } else {
                controller.pause()
            }
        } else {
            if (useFade) {
                controller.volume = 0f
                controller.play()
                rampVolume(controller, from = 0f, to = 1f, durationMs = 240L)
            } else {
                controller.volume = 1f
                controller.play()
            }
        }
    }

    fun skipNext() {
        mediaController?.volume = 1.0f
        mediaController?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val controller = mediaController ?: return
        controller.volume = 1.0f
        if (controller.currentPosition > 3000L) {
            controller.seekTo(0L)
        } else {
            controller.seekToPreviousMediaItem()
        }
    }

    fun seekTo(positionMs: Long) {
        val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(1L))
        mediaController?.seekTo(clamped)
        _uiState.update { it.copy(positionMs = clamped) }
    }

    fun toggleShuffle() {
        val next = !_uiState.value.shuffleEnabled
        mediaController?.shuffleModeEnabled = next
        _uiState.update { it.copy(shuffleEnabled = next) }
    }

    fun cycleRepeatMode() {
        val next = when (_uiState.value.repeatMode) {
            RepeatMode.OFF, RepeatMode.STOP_AFTER_CURRENT -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        mediaController?.repeatMode = when (next) {
            RepeatMode.OFF, RepeatMode.STOP_AFTER_CURRENT -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
        _uiState.update { it.copy(repeatMode = next) }
        showMessage(
            when (next) {
                RepeatMode.ALL -> "전체 반복"
                RepeatMode.ONE -> "현재 곡 반복"
                else -> "반복 해제"
            }
        )
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        val s = speed.coerceIn(0.5f, 2.0f)
        val p = pitch.coerceIn(0.5f, 2.0f)
        mediaController?.playbackParameters = PlaybackParameters(s, p)
        _uiState.update { it.copy(playbackSpeed = s, playbackPitch = p) }
    }

    fun toggleAbRepeatPoint() {
        val pos = _uiState.value.positionMs
        val current = _uiState.value.abRepeat
        val next = when {
            current.pointAMs == null -> AbRepeatState(pointAMs = pos, pointBMs = null)
            current.pointBMs == null && pos > current.pointAMs -> AbRepeatState(current.pointAMs, pos)
            else -> AbRepeatState()
        }
        _uiState.update { it.copy(abRepeat = next) }
    }

    // ==================== ReplayGain 태그 로드 ====================

    private fun loadReplayGainForTrack(track: AudioTrack) {
        viewModelScope.launch {
            val rgDb = container.audioTagManager.readReplayGainDb(track)
            val updated = _uiState.value.dspSettings.copy(currentTrackReplayGainDb = rgDb)
            DspEngineHolder.applySettings(updated)
            _uiState.update { it.copy(dspSettings = updated) }
        }
    }

    // ==================== DDMusic 스타일 가사 기능 ====================

    fun loadLyricsForTrack(track: AudioTrack) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingLyrics = true) }
            val result = container.lyricsRepository.loadLyricsForTrack(track, allowOnlineAutoFetch = true)
            PlaybackLyricsBridge.publish(track.id, result.document)
            _uiState.update {
                it.copy(
                    lyrics = result.document,
                    lyricsCandidates = result.candidates,
                    isLoadingLyrics = false
                )
            }
            if (result.wasAutoFetchedOnline && !result.document.isEmpty) {
                embedLyricsToAudioTag(track, result.document.rawText, 0L, silentPermissionPrompt = true)
                // 제목에 "02. " 등 노이즈가 있었거나 기본 태그가 누락된 상태에서 가사 매칭에 성공한 경우 태그도 함께 정식 곡명으로 보정
                val matched = result.matchedCandidate
                if (_uiState.value.autoFetchMetadataAndArt &&
                    matched != null &&
                    (track.hasMissingBasicTags || FilenameMetadataParser.hasTitleNoise(track.title))
                ) {
                    enrichTrackFromMatchedLyrics(track, matched)
                }
            } else if (result.document.isEmpty) {
                // 태그·정제 제목으로도 가사를 찾지 못한 경우 온디바이스 Whisper AI로 음원에서 가사 추출 → 곡 식별 → 태그/가사 업데이트
                fallbackIdentifyTrackByAudio(track)
            }
        }
    }

    private fun enrichTrackFromMatchedLyrics(track: AudioTrack, matched: LyricsCandidate) {
        if (matched.trackName.isBlank() || matched.artistName.isBlank()) return
        viewModelScope.launch {
            val candidate = container.onlineMetadataRepository
                .suggestMetadata(track, customQuery = "${matched.artistName} ${matched.trackName}")
                .firstOrNull { it.source != MetadataSource.FILENAME_HEURISTIC }
                ?: MetadataCandidate(
                    title = matched.trackName,
                    artist = matched.artistName,
                    album = matched.albumName,
                    albumArtist = matched.artistName,
                    source = MetadataSource.LYRICS_REVERSE_LOOKUP,
                    confidence = 90,
                    lyricsVerified = true
                )

            val canWriteSilently = container.audioTagManager.hasAllFilesAccess()
            var cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
            if (canWriteSilently) {
                val res = container.audioTagManager.writeMetadataToTag(
                    track = track,
                    candidate = candidate,
                    embedArtwork = true,
                    onlyFillMissing = false
                )
                if (res is TagWriteResult.Success) {
                    cachedArt = container.audioTagManager.getCachedArtworkUri(track.id) ?: cachedArt
                }
            } else if (!candidate.artworkUrl.isNullOrBlank()) {
                cachedArt = container.audioTagManager.downloadAndCacheArtwork(track.id, candidate.artworkUrl) ?: cachedArt
            }

            val updatedTrack = track.copy(
                title = candidate.title.ifBlank { track.title },
                artist = candidate.artist.ifBlank { track.artist },
                album = candidate.album.ifBlank { track.album },
                albumArtist = candidate.albumArtist.ifBlank { track.albumArtist },
                year = candidate.year.ifBlank { track.year },
                genre = candidate.genre.ifBlank { track.genre },
                albumArtUri = cachedArt ?: track.albumArtUri
            )
            allRawTracks = allRawTracks.map { if (it.id == updatedTrack.id) updatedTrack else it }
            _uiState.update { state ->
                state.copy(
                    tracks = state.tracks.map { if (it.id == updatedTrack.id) updatedTrack else it },
                    queue = state.queue.map { if (it.id == updatedTrack.id) updatedTrack else it },
                    currentTrack = if (state.currentTrack?.id == updatedTrack.id) updatedTrack else state.currentTrack
                )
            }
        }
    }

    fun searchLyricsOnline(customTitle: String? = null, customArtist: String? = null) {
        val track = _uiState.value.currentTrack ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isSearchingLyrics = true) }
            val candidates = container.lyricsRepository.searchOnlineCandidates(track, customTitle, customArtist)
            _uiState.update {
                it.copy(
                    lyricsCandidates = candidates,
                    isSearchingLyrics = false
                )
            }
            if (candidates.isEmpty()) {
                showMessage("검색된 온라인 가사가 없습니다. 키워드를 수정해 다시 시도해보세요.")
            }
        }
    }

    fun applyLyricsCandidate(candidate: LyricsCandidate) {
        val track = _uiState.value.currentTrack ?: return
        val raw = candidate.bestLyricsText
        if (raw.isBlank()) return
        val parsed = LrcParser.parse(raw, LyricsSource.ONLINE_LRCLIB, 0L)
        PlaybackLyricsBridge.publish(track.id, parsed)
        _uiState.update { it.copy(lyrics = parsed) }
        embedLyricsToAudioTag(track, raw, 0L, silentPermissionPrompt = true)
    }

    fun saveEditedLyrics(rawLyrics: String) {
        val track = _uiState.value.currentTrack ?: return
        val parsed = LrcParser.parse(rawLyrics, LyricsSource.MANUAL_EDIT, 0L)
        PlaybackLyricsBridge.publish(track.id, parsed)
        _uiState.update { it.copy(lyrics = parsed) }
        embedLyricsToAudioTag(track, rawLyrics, 0L)
    }

    fun importLocalLyricsFile(uri: Uri) {
        val track = _uiState.value.currentTrack ?: return
        viewModelScope.launch {
            val content = container.lyricsRepository.readLyricsFromUri(uri)
            if (content.isNullOrBlank()) {
                showMessage("가사 파일을 읽지 못했습니다.")
                return@launch
            }
            val parsed = LrcParser.parse(content, LyricsSource.LOCAL_LRC_FILE, 0L)
            PlaybackLyricsBridge.publish(track.id, parsed)
            _uiState.update { it.copy(lyrics = parsed) }
            embedLyricsToAudioTag(track, content, 0L)
        }
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val track = _uiState.value.currentTrack ?: return
        val currentDoc = _uiState.value.lyrics
        if (!currentDoc.isSynced) return
        val nextOffset = (currentDoc.offsetMs + deltaMs).coerceIn(-15_000L, 15_000L)
        _uiState.update { it.copy(lyrics = currentDoc.copy(offsetMs = nextOffset)) }
        viewModelScope.launch {
            container.lyricsRepository.saveOffsetOnly(track.id, currentDoc.rawText, true, nextOffset)
        }
    }

    fun resetLyricsOffset() {
        val track = _uiState.value.currentTrack ?: return
        val currentDoc = _uiState.value.lyrics
        if (!currentDoc.isSynced) return
        _uiState.update { it.copy(lyrics = currentDoc.copy(offsetMs = 0L)) }
        viewModelScope.launch {
            container.lyricsRepository.saveOffsetOnly(track.id, currentDoc.rawText, true, 0L)
        }
    }

    fun bakeOffsetAndEmbedLyrics() {
        val track = _uiState.value.currentTrack ?: return
        val doc = _uiState.value.lyrics
        if (doc.isEmpty) return
        embedLyricsToAudioTag(track, doc.rawText, doc.offsetMs)
    }

    fun resetLyrics() {
        val track = _uiState.value.currentTrack ?: return
        viewModelScope.launch {
            _uiState.update {
                it.copy(lyrics = LyricsDocument(emptyList(), "", false, LyricsSource.NONE))
            }
            when (val res = container.lyricsRepository.clearLyrics(track)) {
                is TagWriteResult.Success -> showMessage("오디오 태그의 가사를 초기화했습니다.")
                is TagWriteResult.RequiresWritePermission -> {
                    pendingTagAction = PendingTagAction.ClearLyrics(track)
                    _writePermissionRequest.tryEmit(res.intentSender)
                }
                is TagWriteResult.UnsupportedFormat -> showMessage("로컬 캐시 가사를 초기화했습니다.")
                is TagWriteResult.Error -> showMessage(res.message)
            }
        }
    }

    fun adjustLyricsFontSize(deltaSp: Float) {
        _uiState.update { it.copy(lyricsFontSizeSp = (it.lyricsFontSizeSp + deltaSp).coerceIn(13f, 28f)) }
    }

    private fun embedLyricsToAudioTag(
        track: AudioTrack,
        rawLyrics: String,
        offsetMs: Long,
        silentPermissionPrompt: Boolean = false
    ) {
        viewModelScope.launch {
            when (val res = container.lyricsRepository.saveAndEmbedLyrics(track, rawLyrics, offsetMs)) {
                is TagWriteResult.Success -> {
                    val embeddedDoc = LrcParser.parse(
                        if (offsetMs != 0L) LrcParser.applyOffsetToLrc(rawLyrics, offsetMs) else rawLyrics,
                        LyricsSource.EMBEDDED_TAG,
                        0L
                    )
                    _uiState.update { it.copy(lyrics = embeddedDoc) }
                    showMessage("가사를 오디오 파일 태그에 임베딩했습니다.")
                }
                is TagWriteResult.RequiresWritePermission -> {
                    pendingTagAction = PendingTagAction.EmbedLyrics(track, rawLyrics, offsetMs)
                    if (!silentPermissionPrompt) {
                        _writePermissionRequest.tryEmit(res.intentSender)
                    } else {
                        showMessage("환경 설정에서 '모든 파일 접근 권한'을 허용하면 팝업 없이 태그에 자동 임베딩됩니다.")
                    }
                }
                is TagWriteResult.UnsupportedFormat -> {
                    showMessage("${res.extension.uppercase()} 포맷은 태그 쓰기를 지원하지 않아 앱 캐시에 저장했습니다.")
                }
                is TagWriteResult.Error -> showMessage(res.message)
            }
        }
    }

    // ==================== 단건 & 다중 일괄 스마트 자동 태깅 ====================

    fun openAutoTagSuggestions(track: AudioTrack, customQuery: String? = null) {
        _uiState.update {
            it.copy(
                autoTagTargetTrack = track,
                metadataCandidates = emptyList(),
                isSearchingMetadata = true,
                extractedAudioLyricsPreview = null
            )
        }
        viewModelScope.launch {
            val existingLyrics = if (customQuery.isNullOrBlank()) {
                runCatching {
                    container.lyricsRepository.loadLyricsForTrack(track, allowOnlineAutoFetch = false).document.rawText
                }.getOrNull()
            } else {
                null
            }
            val candidates = container.onlineMetadataRepository.suggestMetadata(
                track = track,
                customQuery = customQuery,
                existingLyricsText = existingLyrics
            )
            _uiState.update {
                it.copy(
                    metadataCandidates = candidates,
                    isSearchingMetadata = false
                )
            }
        }
    }

    fun dismissAutoTagDialog() {
        _uiState.update { it.copy(autoTagTargetTrack = null, metadataCandidates = emptyList()) }
    }

    fun applyMetadataCandidate(
        track: AudioTrack,
        candidate: MetadataCandidate,
        autoFetchLyricsAfter: Boolean = true
    ) {
        viewModelScope.launch {
            when (val res = container.audioTagManager.writeMetadataToTag(track, candidate)) {
                is TagWriteResult.Success -> {
                    val cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
                    val updatedTrack = track.copy(
                        title = candidate.title.ifBlank { track.title },
                        artist = candidate.artist.ifBlank { track.artist },
                        album = candidate.album.ifBlank { track.album },
                        albumArtist = candidate.albumArtist.ifBlank { track.albumArtist },
                        year = candidate.year.ifBlank { track.year },
                        genre = candidate.genre.ifBlank { track.genre },
                        albumArtUri = cachedArt ?: track.albumArtUri
                    )
                    allRawTracks = allRawTracks.map { if (it.id == updatedTrack.id) updatedTrack else it }
                    _uiState.update { state ->
                        state.copy(
                            autoTagTargetTrack = null,
                            tracks = state.tracks.map { if (it.id == updatedTrack.id) updatedTrack else it },
                            queue = state.queue.map { if (it.id == updatedTrack.id) updatedTrack else it },
                            currentTrack = if (state.currentTrack?.id == updatedTrack.id) updatedTrack else state.currentTrack
                        )
                    }
                    showMessage("오디오 태그(제목/가수/앨범)를 업데이트했습니다.")
                    if (autoFetchLyricsAfter) {
                        val preVerifiedLyrics = candidate.verifiedLyricsText
                        if (!preVerifiedLyrics.isNullOrBlank()) {
                            embedLyricsToAudioTag(updatedTrack, preVerifiedLyrics, 0L, silentPermissionPrompt = true)
                        } else {
                            loadLyricsForTrack(updatedTrack)
                        }
                    }
                }
                is TagWriteResult.RequiresWritePermission -> {
                    pendingTagAction = PendingTagAction.WriteMetadata(track, candidate, autoFetchLyricsAfter)
                    _writePermissionRequest.tryEmit(res.intentSender)
                }
                is TagWriteResult.UnsupportedFormat -> {
                    showMessage("${res.extension.uppercase()} 파일은 태그 편집을 지원하지 않습니다.")
                }
                is TagWriteResult.Error -> showMessage(res.message)
            }
        }
    }

    /**
     * 태그가 누락된 모든 곡에 대해 1회 일괄 권한 승인 후
     * 가사 역추적/교차 검증 기반 메타데이터 보완 + 가사 임베딩을 순차 수행합니다.
     */
    fun startBatchAutoTagForMissingTracks() {
        val targets = _uiState.value.tracks.filter {
            it.hasMissingBasicTags && container.audioTagManager.isFormatSupported(it.displayName)
        }
        if (targets.isEmpty()) {
            showMessage("일괄 보완할 태그 누락 곡이 없습니다.")
            return
        }
        launchBatchAutoTag(targets)
    }

    /**
     * 사용자가 선택한 임의의 곡 목록(태그 유무 무관)에 대해 일괄 스마트 태그 보완을 수행합니다.
     */
    fun startBatchAutoTagForTrackIds(trackIds: List<Long>) {
        val idSet = trackIds.toSet()
        val targets = _uiState.value.tracks.filter {
            it.id in idSet && container.audioTagManager.isFormatSupported(it.displayName)
        }
        if (targets.isEmpty()) {
            showMessage("태그 보완을 지원하는 선택 곡이 없습니다.")
            return
        }
        if (targets.size == 1) {
            openAutoTagSuggestions(targets.first())
            return
        }
        launchBatchAutoTag(targets)
    }

    private fun launchBatchAutoTag(targets: List<AudioTrack>) {
        val batchIntent = container.audioTagManager.createBatchWriteRequest(targets)
        if (batchIntent != null) {
            pendingTagAction = PendingTagAction.BatchAutoTag(targets)
            _writePermissionRequest.tryEmit(batchIntent)
        } else {
            executeBatchAutoTag(targets)
        }
    }

    private fun executeBatchAutoTag(targets: List<AudioTrack>) {
        batchJob?.cancel()
        batchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    batchProgress = BatchProgressState(
                        isRunning = true,
                        totalCount = targets.size,
                        processedCount = 0
                    )
                )
            }

            var taggedCount = 0
            var lyricsCount = 0
            var skippedCount = 0

            for ((index, track) in targets.withIndex()) {
                if (!isActive) break
                _uiState.update {
                    it.copy(
                        batchProgress = it.batchProgress.copy(
                            processedCount = index,
                            currentTrackTitle = track.displayName
                        )
                    )
                }

                // 1. 기존 가사 역추적 + 온라인 DB & LRCLIB 가사·재생길이 교차 검증
                //    실패 시 온디바이스 Whisper AI가 설치되어 있으면 음원에서 가사 추출 → 곡 식별 폴백
                val existingLyrics = runCatching {
                    container.lyricsRepository.loadLyricsForTrack(track, allowOnlineAutoFetch = false).document.rawText
                }.getOrNull()
                var bestMeta = container.onlineMetadataRepository.findBestAutomaticMatch(track, existingLyrics)
                if (bestMeta == null && container.whisperRecognizer.isModelReady()) {
                    val snippet = container.whisperRecognizer.extractLyricsSnippetFromAudio(track)
                    if (!snippet.isNullOrBlank()) {
                        bestMeta = container.onlineMetadataRepository
                            .identifyByExtractedLyrics(track, snippet)
                            .firstOrNull { it.confidence >= 80 }
                    }
                }
                var effectiveTrack = track
                if (bestMeta != null && bestMeta.title.isNotBlank()) {
                    val writeRes = container.audioTagManager.writeMetadataToTag(track, bestMeta)
                    if (writeRes is TagWriteResult.Success) {
                        taggedCount++
                        val cachedArt = container.audioTagManager.getCachedArtworkUri(track.id)
                        effectiveTrack = track.copy(
                            title = bestMeta.title,
                            artist = bestMeta.artist.ifBlank { track.artist },
                            album = bestMeta.album.ifBlank { track.album },
                            albumArtist = bestMeta.albumArtist.ifBlank { track.albumArtist },
                            year = bestMeta.year.ifBlank { track.year },
                            genre = bestMeta.genre.ifBlank { track.genre },
                            albumArtUri = cachedArt ?: track.albumArtUri
                        )
                        allRawTracks = allRawTracks.map { if (it.id == effectiveTrack.id) effectiveTrack else it }
                    }
                } else {
                    skippedCount++
                }

                // 2. 교차 검증된 가사 우선 사용 (없을 시 LRCLIB 검색) 후 오디오 태그 임베딩
                val bestLyrics = bestMeta?.verifiedLyricsText?.takeIf { it.isNotBlank() }
                    ?: container.lyricsRepository.searchOnlineCandidates(effectiveTrack)
                        .firstOrNull()?.bestLyricsText
                if (!bestLyrics.isNullOrBlank()) {
                    val lyricRes = container.lyricsRepository.saveAndEmbedLyrics(effectiveTrack, bestLyrics, 0L)
                    if (lyricRes is TagWriteResult.Success) {
                        lyricsCount++
                    }
                }

                _uiState.update { state ->
                    state.copy(
                        tracks = state.tracks.map { if (it.id == effectiveTrack.id) effectiveTrack else it },
                        queue = state.queue.map { if (it.id == effectiveTrack.id) effectiveTrack else it },
                        currentTrack = if (state.currentTrack?.id == effectiveTrack.id) effectiveTrack else state.currentTrack,
                        batchProgress = state.batchProgress.copy(
                            processedCount = index + 1,
                            taggedCount = taggedCount,
                            lyricsEmbeddedCount = lyricsCount
                        )
                    )
                }
            }

            val skippedSuffix = if (skippedCount > 0) " (확인 필요 ${skippedCount}곡 건너뜀)" else ""
            _uiState.update {
                it.copy(
                    batchProgress = it.batchProgress.copy(
                        isRunning = false,
                        completedMessage = "총 ${targets.size}곡 중 검증 보완 ${taggedCount}곡 · 가사 ${lyricsCount}곡 완료$skippedSuffix"
                    )
                )
            }
        }
    }

    fun cancelOrDismissBatchProgress() {
        batchJob?.cancel()
        _uiState.update { it.copy(batchProgress = BatchProgressState()) }
    }

    fun onWritePermissionResult(granted: Boolean) {
        val action = pendingTagAction
        pendingTagAction = null
        if (!granted || action == null) {
            showMessage("파일 쓰기 권한이 거부되어 태그에 기록하지 못했습니다.")
            return
        }
        when (action) {
            is PendingTagAction.EmbedLyrics -> embedLyricsToAudioTag(action.track, action.rawLyrics, action.offsetMs)
            is PendingTagAction.ClearLyrics -> resetLyrics()
            is PendingTagAction.WriteMetadata -> applyMetadataCandidate(action.track, action.candidate, action.autoFetchLyricsAfter)
            is PendingTagAction.BatchAutoTag -> executeBatchAutoTag(action.tracks)
        }
    }

    // ==================== 음장(DSP) & 출력 기기별 프로파일 자동 전환 ====================

    fun updateDspSettings(transform: (DspSettings) -> DspSettings) {
        val rawNext = transform(_uiState.value.dspSettings)
        // EQ 또는 음장효과가 하나라도 활성화된 경우에만 DSP 엔진 자동 ON
        val next = rawNext.copy(enabled = rawNext.hasActiveEffects)
        DspEngineHolder.applySettings(next)
        _uiState.update { it.copy(dspSettings = next) }
        if (_uiState.value.autoSwitchProfileEnabled) {
            val activeDevice = _uiState.value.currentOutputDevice
            viewModelScope.launch {
                container.sfxProfileManager.saveProfile(activeDevice, next)
            }
        }
    }

    fun applyEqPreset(presetName: String) {
        val gains = DspAudioProcessor.PRESETS_10_BAND[presetName] ?: return
        updateDspSettings {
            it.copy(
                eqEnabled = true,
                is20Band = false,
                bandGainsDb = gains,
                presetName = presetName
            )
        }
    }

    fun setAutoSwitchProfile(enabled: Boolean) {
        container.libraryPreferences.setAutoSwitchOutputProfile(enabled)
        container.sfxProfileManager.separateBluetoothProfiles = true
        _uiState.update { it.copy(autoSwitchProfileEnabled = enabled, separateBluetoothProfiles = true) }
        if (enabled) {
            val device = container.sfxProfileManager.detectCurrentOutputDevice()
            _uiState.update { it.copy(currentOutputDevice = device) }
            viewModelScope.launch {
                val loaded = container.sfxProfileManager.loadProfile(device)
                    .copy(currentTrackReplayGainDb = _uiState.value.dspSettings.currentTrackReplayGainDb)
                val synced = loaded.copy(enabled = loaded.hasActiveEffects)
                DspEngineHolder.applySettings(synced)
                _uiState.update { it.copy(dspSettings = synced) }
            }
        }
    }

    fun setSeparateBluetoothProfiles(enabled: Boolean) {
        container.sfxProfileManager.separateBluetoothProfiles = enabled
        val refreshed = container.sfxProfileManager.detectCurrentOutputDevice()
        _uiState.update {
            it.copy(
                separateBluetoothProfiles = enabled,
                currentOutputDevice = refreshed
            )
        }
        viewModelScope.launch {
            val loaded = container.sfxProfileManager.loadProfile(refreshed)
                .copy(currentTrackReplayGainDb = _uiState.value.dspSettings.currentTrackReplayGainDb)
            DspEngineHolder.applySettings(loaded)
            _uiState.update { it.copy(dspSettings = loaded) }
        }
    }

    fun updateTransitionSettings(transform: (PlaybackTransitionSettings) -> PlaybackTransitionSettings) {
        _uiState.update { it.copy(transitionSettings = transform(it.transitionSettings)) }
    }

    // ==================== 긴 트랙 이어듣기 (Resume) ====================

    private fun saveResumePositionIfLongTrack() {
        val track = _uiState.value.currentTrack ?: return
        val pos = _uiState.value.positionMs
        if (track.durationMs >= 600_000L && pos > 5_000L && pos < track.durationMs - 10_000L) {
            viewModelScope.launch {
                container.database.resumePositionDao().upsert(ResumePositionEntity(track.id, pos))
            }
        }
    }

    private fun restoreResumePositionIfNeeded(track: AudioTrack) {
        if (track.durationMs < 600_000L) return
        viewModelScope.launch {
            val saved = container.database.resumePositionDao().getByTrackId(track.id)
            if (saved != null && saved.positionMs > 5_000L && saved.positionMs < track.durationMs - 10_000L) {
                mediaController?.seekTo(saved.positionMs)
                showMessage("마지막 재생 위치부터 이어듣기합니다.")
            }
        }
    }

    // ==================== Phase 3: 슬립 타이머 · 흔들기(Shake) · 플레이리스트 & M3U ====================

    fun startSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
            return
        }
        val totalSec = minutes * 60L
        _uiState.update { it.copy(sleepTimer = SleepTimerState(remainingSeconds = totalSec, stopAfterCurrentTrack = false)) }
        showMessage("슬립 타이머 설정: ${minutes}분 후 재생 정지")

        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (remaining > 0 && isActive) {
                delay(1000L)
                remaining--
                _uiState.update { it.copy(sleepTimer = it.sleepTimer.copy(remainingSeconds = remaining)) }
            }
            if (isActive && remaining == 0L) {
                val controller = mediaController
                if (controller != null && controller.isPlaying) {
                    rampVolume(controller, from = controller.volume, to = 0f, durationMs = 1200L) {
                        controller.pause()
                        controller.volume = 1.0f
                    }
                }
                _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
                showMessage("슬립 타이머가 종료되어 재생을 멈췄습니다.")
            }
        }
    }

    fun setSleepStopAfterCurrentTrack() {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimer = SleepTimerState(remainingSeconds = 0L, stopAfterCurrentTrack = true)) }
        showMessage("슬립 타이머: 현재 곡이 끝나면 재생을 정지합니다.")
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        _uiState.update { it.copy(sleepTimer = SleepTimerState()) }
        showMessage("슬립 타이머를 해제했습니다.")
    }

    fun setShakeToSkip(enabled: Boolean) {
        _uiState.update { it.copy(shakeToSkipEnabled = enabled) }
        if (enabled) {
            container.shakeDetector.sensitivity = _uiState.value.shakeSensitivity
            container.shakeDetector.start {
                if (_uiState.value.isPlaying) {
                    skipNext()
                    showMessage("흔들기 감지: 다음 곡 재생")
                }
            }
        } else {
            container.shakeDetector.stop()
        }
    }

    fun setShakeSensitivity(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        container.shakeDetector.sensitivity = clamped
        _uiState.update { it.copy(shakeSensitivity = clamped) }
    }

    fun loadPlaylists() {
        viewModelScope.launch {
            val dao = container.database.playlistDao()
            val entities = withContext(Dispatchers.IO) { dao.getAllPlaylists() }
            val result = withContext(Dispatchers.IO) {
                entities.map { entity ->
                    UserPlaylist(
                        id = entity.id,
                        name = entity.name,
                        trackIds = dao.getTrackIdsForPlaylist(entity.id)
                    )
                }
            }
            _uiState.update { it.copy(playlists = result) }
        }
    }

    fun createPlaylist(name: String) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) {
                container.database.playlistDao().insertPlaylist(PlaylistEntity(name = trimmed))
            }
            loadPlaylists()
            _uiState.update { it.copy(selectedPlaylistId = newId) }
            showMessage("재생목록 '$trimmed' 생성 완료")
        }
    }

    fun createPlaylistWithTracks(name: String, trackIds: List<Long>) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) {
                val dao = container.database.playlistDao()
                val id = dao.insertPlaylist(PlaylistEntity(name = trimmed))
                dao.insertPlaylistTracks(
                    trackIds.distinct().mapIndexed { idx, tid ->
                        PlaylistTrackEntity(playlistId = id, trackId = tid, position = idx)
                    }
                )
                id
            }
            loadPlaylists()
            _uiState.update { it.copy(selectedPlaylistId = newId) }
            showMessage("'$trimmed' 재생목록에 ${trackIds.distinct().size}곡을 저장했습니다.")
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                val dao = container.database.playlistDao()
                dao.clearPlaylistTracks(playlistId)
                dao.deletePlaylist(playlistId)
            }
            _uiState.update {
                it.copy(selectedPlaylistId = if (it.selectedPlaylistId == playlistId) null else it.selectedPlaylistId)
            }
            loadPlaylists()
            showMessage("재생목록을 삭제했습니다.")
        }
    }

    fun addTrackToPlaylist(playlistId: Long, track: AudioTrack) {
        addTracksToPlaylist(playlistId, listOf(track.id))
    }

    fun addTracksToPlaylist(playlistId: Long, trackIds: List<Long>) {
        if (trackIds.isEmpty()) return
        viewModelScope.launch {
            val addedCount = withContext(Dispatchers.IO) {
                val dao = container.database.playlistDao()
                val existing = dao.getTrackIdsForPlaylist(playlistId)
                val existingSet = existing.toSet()
                val newIds = trackIds.distinct().filter { it !in existingSet }
                dao.insertPlaylistTracks(
                    newIds.mapIndexed { idx, tid ->
                        PlaylistTrackEntity(
                            playlistId = playlistId,
                            trackId = tid,
                            position = existing.size + idx
                        )
                    }
                )
                newIds.size
            }
            loadPlaylists()
            showMessage(
                if (addedCount > 0) "재생목록에 ${addedCount}곡을 추가했습니다."
                else "선택한 곡들이 이미 재생목록에 있습니다."
            )
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                container.database.playlistDao().removeTrackFromPlaylist(playlistId, trackId)
            }
            loadPlaylists()
            showMessage("재생목록에서 곡을 제거했습니다.")
        }
    }

    fun playPlaylist(playlist: UserPlaylist) {
        val trackMap = _uiState.value.tracks.associateBy { it.id }
        val resolved = playlist.trackIds.mapNotNull { trackMap[it] }
        if (resolved.isEmpty()) {
            showMessage("재생목록에 재생 가능한 곡이 없습니다.")
            return
        }
        playTrackList(resolved, 0)
    }

    fun importM3uPlaylist(uri: Uri) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val content = withContext(Dispatchers.IO) {
                try {
                    app.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                } catch (_: Exception) {
                    null
                }
            }
            if (content.isNullOrBlank()) {
                showMessage("M3U 파일을 읽지 못했습니다.")
                return@launch
            }
            val entries = M3uPlaylistCodec.parseEntries(content)
            val matched = M3uPlaylistCodec.matchTracks(entries, _uiState.value.tracks)
            if (matched.isEmpty()) {
                showMessage("M3U 파일과 일치하는 로컬 곡을 찾지 못했습니다.")
                return@launch
            }
            val playlistName = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')
                ?.ifBlank { "가져온 재생목록" } ?: "가져온 재생목록"

            withContext(Dispatchers.IO) {
                val dao = container.database.playlistDao()
                val newId = dao.insertPlaylist(PlaylistEntity(name = playlistName))
                dao.insertPlaylistTracks(
                    matched.mapIndexed { idx, track ->
                        PlaylistTrackEntity(playlistId = newId, trackId = track.id, position = idx)
                    }
                )
            }
            loadPlaylists()
            showMessage("'$playlistName'으로 ${matched.size}곡을 가져왔습니다.")
        }
    }

    fun exportPlaylistToM3u(playlist: UserPlaylist, targetUri: Uri) {
        viewModelScope.launch {
            val trackMap = _uiState.value.tracks.associateBy { it.id }
            val tracks = playlist.trackIds.mapNotNull { trackMap[it] }
            val encoded = M3uPlaylistCodec.encode(playlist.name, tracks)
            val ok = withContext(Dispatchers.IO) {
                try {
                    getApplication<Application>().contentResolver.openOutputStream(targetUri, "wt")?.use { out ->
                        out.write(encoded.toByteArray(Charsets.UTF_8))
                    }
                    true
                } catch (_: Exception) {
                    false
                }
            }
            showMessage(if (ok) "M3U8 파일로 ${tracks.size}곡을 내보냈습니다." else "M3U8 내보내기에 실패했습니다.")
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
    }

    override fun onCleared() {
        container.sfxProfileManager.stopMonitoring()
        container.shakeDetector.stop()
        fadeJob?.cancel()
        batchJob?.cancel()
        sleepTimerJob?.cancel()
        mediaController?.removeListener(playerListener)
        mediaController?.release()
        super.onCleared()
    }
}
