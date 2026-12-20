package com.lyricsync.player

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.lyricsync.player.data.model.UserPlaylist
import com.lyricsync.player.ui.PlayerViewModel
import com.lyricsync.player.ui.screens.AppSettingsDialog
import com.lyricsync.player.ui.screens.AutoTagDialog
import com.lyricsync.player.ui.screens.EqualizerScreen
import com.lyricsync.player.ui.screens.LibraryScreen
import com.lyricsync.player.ui.screens.NowPlayingScreen
import com.lyricsync.player.ui.screens.SaveTracksToPlaylistDialog
import com.lyricsync.player.ui.theme.LyricSyncTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        applyNavigationBarVisibility()
        setContent {
            LyricSyncRoot(onExitApp = { finish() })
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyNavigationBarVisibility()
        }
    }

    private fun applyNavigationBarVisibility() {
        val hideNav = (application as? LyricSyncApp)?.container?.libraryPreferences?.isHideSystemNavBar() ?: true
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hideNav) {
            controller.hide(WindowInsetsCompat.Type.navigationBars())
        } else {
            controller.show(WindowInsetsCompat.Type.navigationBars())
        }
    }
}

@Composable
private fun LyricSyncRoot(
    onExitApp: () -> Unit,
    vm: PlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val state by vm.uiState.collectAsState()
    val navController = rememberNavController()
    var showSettingsDialog by remember { mutableStateOf(false) }
    var pendingPlaylistTrackIds by remember { mutableStateOf<List<Long>?>(null) }

    // 음악 재생 중 화면 계속 켜기 (기본 ON; 끄면 시스템 화면 꺼짐 설정 따름)
    DisposableEffect(state.keepScreenOnWhilePlaying, state.isPlaying) {
        val activity = context as? Activity
        if (state.keepScreenOnWhilePlaying && state.isPlaying) {
            activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Android 11+ '모든 파일 접근 권한(MANAGE_EXTERNAL_STORAGE)' 설정 화면 런처
    val allFilesAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        vm.refreshAllFilesAccess()
    }

    fun launchAllFilesAccessSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val intent = try {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
            } catch (_: Exception) {
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            }
            allFilesAccessLauncher.launch(intent)
        }
    }

    LyricSyncTheme(
        themeMode = state.appThemeMode,
        hideSystemNavBar = state.hideSystemNavBar
    ) {

    val audioPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, audioPermission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasAudioPermission = grants[audioPermission] == true
        if (hasAudioPermission) {
            vm.loadLibrary()
        }
    }

    // Android 11+ MediaStore 오디오 파일 태그 쓰기 승인 런처
    val writePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        vm.onWritePermissionResult(result.resultCode == Activity.RESULT_OK)
    }

    // 로컬 .lrc / .txt 파일 가져오기 런처
    val localLrcPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importLocalLyricsFile(uri)
        }
    }

    // M3U / M3U8 플레이리스트 가져오기 런처
    val m3uImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vm.importM3uPlaylist(uri)
        }
    }

    // M3U8 플레이리스트 내보내기 런처
    var playlistPendingExport by remember { mutableStateOf<UserPlaylist?>(null) }
    val m3uExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("audio/x-mpegurl")
    ) { uri ->
        val pl = playlistPendingExport
        playlistPendingExport = null
        if (uri != null && pl != null) {
            vm.exportPlaylistToM3u(pl, uri)
        }
    }

    // 설정 파일 수동 내보내기 / 불러오기 런처
    val settingsExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) vm.exportSettingsToUri(uri)
    }
    val settingsImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) vm.importSettingsFromUri(uri)
    }

    LaunchedEffect(Unit) {
        if (hasAudioPermission) {
            vm.loadLibrary()
        } else {
            val toRequest = buildList {
                add(audioPermission)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(toRequest)
        }
    }

    LaunchedEffect(Unit) {
        vm.writePermissionRequest.collect { intentSender ->
            writePermissionLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
        }
    }

    // 업데이트 APK 다운로드 완료 시 Android 패키지 설치 화면 자동 실행
    LaunchedEffect(Unit) {
        vm.installApkIntent.collect { intent ->
            runCatching { context.startActivity(intent) }
                .onFailure {
                    Toast.makeText(context, "설치 화면을 열지 못했습니다: ${it.localizedMessage}", Toast.LENGTH_LONG).show()
                }
        }
    }

    LaunchedEffect(state.statusMessage) {
        val msg = state.statusMessage
        if (msg != null) {
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            vm.clearStatusMessage()
        }
    }

    if (!hasAudioPermission) {
        Scaffold { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("기기의 음악 파일을 불러오기 위해 오디오 접근 권한이 필요합니다.")
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { permissionLauncher.launch(arrayOf(audioPermission)) }) {
                        Text("권한 허용하기")
                    }
                }
            }
        }
        return@LyricSyncTheme
    }

    NavHost(navController = navController, startDestination = "library") {
        composable("library") {
            LibraryScreen(
                state = state,
                onSearchQueryChange = vm::updateSearchQuery,
                onSelectTab = vm::selectLibraryTab,
                onSelectFolder = vm::selectFolder,
                onSelectAlbum = vm::selectAlbum,
                onSelectArtist = vm::selectArtist,
                onSelectPlaylist = vm::selectPlaylist,
                onExcludeFolders = vm::excludeFolders,
                onRestoreExcludedFolder = vm::restoreExcludedFolder,
                onToggleAutoExcludeRecordings = vm::setAutoExcludeRecordings,
                onOpenSettings = { showSettingsDialog = true },
                onExitApp = onExitApp,
                onRefreshLibrary = vm::loadLibrary,
                onPlayTracks = { list, index ->
                    vm.playTrackList(list, index)
                    navController.navigate("now_playing")
                },
                onOpenNowPlaying = { navController.navigate("now_playing") },
                onTogglePlayPause = vm::togglePlayPause,
                onSkipNext = vm::skipNext,
                onOpenEqualizer = { navController.navigate("equalizer") },
                onOpenAutoTag = { track -> vm.openAutoTagSuggestions(track) },
                onStartBatchAutoTag = vm::startBatchAutoTagForMissingTracks,
                onStartBatchAutoTagForTracks = vm::startBatchAutoTagForTrackIds,
                onCancelOrDismissBatch = vm::cancelOrDismissBatchProgress,
                onCreatePlaylist = vm::createPlaylist,
                onCreatePlaylistWithTracks = vm::createPlaylistWithTracks,
                onDeletePlaylist = vm::deletePlaylist,
                onAddTracksToPlaylist = vm::addTracksToPlaylist,
                onRemoveTrackFromPlaylist = vm::removeTrackFromPlaylist,
                onImportM3u = { m3uImportLauncher.launch(arrayOf("*/*")) },
                onExportM3u = { pl ->
                    playlistPendingExport = pl
                    m3uExportLauncher.launch("${pl.name}.m3u8")
                }
            )
        }

        composable("now_playing") {
            NowPlayingScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onTogglePlayPause = vm::togglePlayPause,
                onSkipNext = vm::skipNext,
                onSkipPrev = vm::skipPrevious,
                onSeekTo = vm::seekTo,
                onToggleShuffle = vm::toggleShuffle,
                onCycleRepeat = vm::cycleRepeatMode,
                onToggleAbRepeat = vm::toggleAbRepeatPoint,
                onSetSpeedAndPitch = vm::setPlaybackSpeedAndPitch,
                onStartSleepTimer = vm::startSleepTimer,
                onSetSleepStopAfterCurrent = vm::setSleepStopAfterCurrentTrack,
                onCancelSleepTimer = vm::cancelSleepTimer,
                onSetShakeToSkip = vm::setShakeToSkip,
                onSetShakeSensitivity = vm::setShakeSensitivity,
                onOpenEqualizer = { navController.navigate("equalizer") },
                onOpenAutoTag = { state.currentTrack?.let { vm.openAutoTagSuggestions(it) } },
                onSearchLyrics = vm::searchLyricsOnline,
                onSelectLyricsCandidate = vm::applyLyricsCandidate,
                onImportLocalLyrics = { localLrcPicker.launch(arrayOf("text/*", "application/octet-stream")) },
                onSaveEditedLyrics = vm::saveEditedLyrics,
                onAdjustLyricsOffset = vm::adjustLyricsOffset,
                onResetLyricsOffset = vm::resetLyricsOffset,
                onEmbedLyricsToTag = vm::bakeOffsetAndEmbedLyrics,
                onResetLyrics = vm::resetLyrics,
                onAdjustLyricsFontSize = vm::adjustLyricsFontSize,
                onCycleDisplayMode = vm::cyclePlayerDisplayMode,
                onAddCurrentTrackToPlaylist = {
                    state.currentTrack?.let { pendingPlaylistTrackIds = listOf(it.id) }
                },
                onOpenSettings = { showSettingsDialog = true }
            )
        }

        composable("equalizer") {
            EqualizerScreen(
                settings = state.dspSettings,
                outputDevice = state.currentOutputDevice,
                autoSwitchProfile = state.autoSwitchProfileEnabled,
                transitionSettings = state.transitionSettings,
                onUpdateSettings = vm::updateDspSettings,
                onApplyPreset = vm::applyEqPreset,
                onToggleAutoSwitchProfile = vm::setAutoSwitchProfile,
                onUpdateTransitionSettings = vm::updateTransitionSettings,
                onBack = { navController.popBackStack() }
            )
        }
    }

    if (showSettingsDialog) {
        AppSettingsDialog(
            currentTheme = state.appThemeMode,
            currentDisplayMode = state.playerDisplayMode,
            hasAllFilesAccess = state.hasAllFilesAccess,
            autoEmbedLyrics = state.autoEmbedLyrics,
            autoFetchMetadataAndArt = state.autoFetchMetadataAndArt,
            keepScreenOnWhilePlaying = state.keepScreenOnWhilePlaying,
            hideSystemNavBar = state.hideSystemNavBar,
            androidAutoLyricsEnabled = state.androidAutoLyricsEnabled,
            flatFolderView = state.flatFolderView,
            autoExcludeRecordings = state.autoExcludeRecordings,
            hasExternalSettingsFile = state.hasExternalSettingsFile,
            isCheckingUpdate = state.isCheckingUpdate,
            availableUpdate = state.availableUpdate,
            updateStatusText = state.updateStatusText,
            isDownloadingUpdate = state.isDownloadingUpdate,
            updateDownloadProgress = state.updateDownloadProgress,
            geminiApiKeyMasked = state.geminiApiKeyMasked,
            isUsingCustomGeminiKey = state.isUsingCustomGeminiKey,
            hasDefaultGeminiKey = state.hasDefaultGeminiKey,
            isTestingGeminiKey = state.isTestingGeminiKey,
            geminiTestStatus = state.geminiTestStatus,
            onSelectTheme = vm::setAppThemeMode,
            onSelectDisplayMode = vm::setPlayerDisplayMode,
            onRequestAllFilesAccess = { launchAllFilesAccessSettings() },
            onToggleAutoEmbedLyrics = vm::setAutoEmbedLyrics,
            onToggleAutoFetchMetadataAndArt = vm::setAutoFetchMetadataAndArt,
            onToggleKeepScreenOn = vm::setKeepScreenOnWhilePlaying,
            onToggleHideSystemNavBar = vm::setHideSystemNavBar,
            onToggleAndroidAutoLyrics = vm::setAndroidAutoLyricsEnabled,
            onToggleFlatFolderView = vm::setFlatFolderView,
            onToggleAutoExcludeRecordings = vm::setAutoExcludeRecordings,
            onCheckForUpdate = { vm.checkForAppUpdate(silent = false) },
            onDownloadAndInstallUpdate = vm::downloadAndInstallUpdate,
            onSaveGeminiApiKey = vm::saveCustomGeminiApiKey,
            onResetGeminiApiKeyToDefault = vm::resetGeminiApiKeyToDefault,
            onTestGeminiApiKey = vm::testGeminiApiKey,
            onExportSettings = { settingsExportLauncher.launch("lyricsync_settings.json") },
            onImportSettings = { settingsImportLauncher.launch(arrayOf("application/json", "text/*", "*/*")) },
            onUninstallApp = { deleteSettings ->
                if (deleteSettings) {
                    vm.deleteExternalSettingsFile()
                }
                showSettingsDialog = false
                runCatching {
                    val uninstallIntent = Intent(
                        Intent.ACTION_DELETE,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(uninstallIntent)
                }.onFailure {
                    Toast.makeText(context, "앱 삭제 화면을 열지 못했습니다.", Toast.LENGTH_SHORT).show()
                }
            },
            onOpenUrl = { url ->
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                }
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    val autoTagTarget = state.autoTagTargetTrack
    if (autoTagTarget != null) {
        AutoTagDialog(
            track = autoTagTarget,
            candidates = state.metadataCandidates,
            isSearching = state.isSearchingMetadata,
            onSearch = { q -> vm.openAutoTagSuggestions(autoTagTarget, q) },
            onApply = { cand, fetchLyrics -> vm.applyMetadataCandidate(autoTagTarget, cand, fetchLyrics) },
            onDismiss = vm::dismissAutoTagDialog
        )
    }

    val pendingPlIds = pendingPlaylistTrackIds
    if (pendingPlIds != null) {
        SaveTracksToPlaylistDialog(
            selectedCount = pendingPlIds.size,
            playlists = state.playlists,
            onCreateNewPlaylist = { name -> vm.createPlaylistWithTracks(name, pendingPlIds) },
            onAddToExistingPlaylist = { plId -> vm.addTracksToPlaylist(plId, pendingPlIds) },
            onDismiss = { pendingPlaylistTrackIds = null }
        )
    }
    }
}
