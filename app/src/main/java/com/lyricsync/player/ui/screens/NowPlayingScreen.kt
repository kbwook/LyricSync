package com.lyricsync.player.ui.screens

import android.graphics.drawable.BitmapDrawable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.lyricsync.player.data.model.LyricsCandidate
import com.lyricsync.player.data.model.RepeatMode
import com.lyricsync.player.ui.LyricSyncUiState
import com.lyricsync.player.ui.theme.DeepBg
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingScreen(
    state: LyricSyncUiState,
    onBack: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrev: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleAbRepeat: () -> Unit,
    onSetSpeedAndPitch: (Float, Float) -> Unit,
    onStartSleepTimer: (Int) -> Unit,
    onSetSleepStopAfterCurrent: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onSetShakeToSkip: (Boolean) -> Unit,
    onSetShakeSensitivity: (Float) -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAutoTag: () -> Unit,
    onSearchLyrics: (String?, String?) -> Unit,
    onSelectLyricsCandidate: (LyricsCandidate) -> Unit,
    onImportLocalLyrics: () -> Unit,
    onSaveEditedLyrics: (String) -> Unit,
    onAdjustLyricsOffset: (Long) -> Unit,
    onResetLyricsOffset: () -> Unit,
    onEmbedLyricsToTag: () -> Unit,
    onResetLyrics: () -> Unit,
    onAdjustLyricsFontSize: (Float) -> Unit,
    onApplyEqPreset: (String) -> Unit
) {
    val context = LocalContext.current
    val track = state.currentTrack
    var showLyricsMode by remember { mutableStateOf(true) }
    var showLyricsSearchDialog by remember { mutableStateOf(false) }
    var showLyricsEditDialog by remember { mutableStateOf(false) }
    var showLyricsSyncDialog by remember { mutableStateOf(false) }
    var showSpeedPitchDialog by remember { mutableStateOf(false) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    val baseBg = MaterialTheme.colorScheme.background
    val baseTop = MaterialTheme.colorScheme.surfaceVariant
    // 앨범아트 기반 동적 배경 색상 추출 (현재 테마 배경과 자연스럽게 블렌딩)
    var extractedColor by remember(baseTop) { mutableStateOf(baseTop) }
    LaunchedEffect(track?.albumArtUri, baseTop) {
        val uri = track?.albumArtUri
        if (uri == null) {
            extractedColor = baseTop
            return@LaunchedEffect
        }
        val colorInt = withContext(Dispatchers.IO) {
            try {
                val loader = ImageLoader(context)
                val req = ImageRequest.Builder(context)
                    .data(uri)
                    .allowHardware(false)
                    .size(200)
                    .build()
                val result = loader.execute(req)
                val bitmap = (result as? SuccessResult)?.drawable?.let { (it as? BitmapDrawable)?.bitmap }
                if (bitmap != null) {
                    val palette = Palette.from(bitmap).generate()
                    palette.getDarkVibrantColor(
                        palette.getDarkMutedColor(
                            palette.getDominantColor(0xFF1F1A38.toInt())
                        )
                    )
                } else null
            } catch (_: Exception) {
                null
            }
        }
        extractedColor = if (colorInt != null) Color(colorInt) else baseTop
    }

    val animatedTopColor by animateColorAsState(targetValue = extractedColor, label = "albumBg")
    val bgBrush = Brush.verticalGradient(
        colors = listOf(animatedTopColor.copy(alpha = 0.45f), baseBg, baseBg)
    )

    Scaffold(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.background(bgBrush),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                title = {
                    Column {
                        Text(
                            text = track?.title ?: "재생 중인 곡 없음",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (track != null) {
                            Text(
                                text = "${track.artist} · ${track.formatLabel}".trim(' ', '·'),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    IconButton(onClick = { showLyricsMode = !showLyricsMode }) {
                        Icon(
                            Icons.Default.Lyrics,
                            contentDescription = "가사 전환",
                            tint = if (showLyricsMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            Icons.Default.Equalizer,
                            contentDescription = "이퀄라이저",
                            tint = if (state.dspSettings.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    if (track != null) {
                        Box {
                            IconButton(onClick = { showMoreMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "더보기 메뉴")
                            }
                            DropdownMenu(
                                expanded = showMoreMenu,
                                onDismissRequest = { showMoreMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Sync, contentDescription = null) },
                                    text = { Text("가사 싱크 · 글꼴 조절") },
                                    onClick = {
                                        showMoreMenu = false
                                        showLyricsSyncDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    text = { Text("온라인 가사 검색 / 버전 선택") },
                                    onClick = {
                                        showMoreMenu = false
                                        showLyricsSearchDialog = true
                                        if (state.lyricsCandidates.isEmpty()) {
                                            onSearchLyrics(null, null)
                                        }
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.FileOpen, contentDescription = null) },
                                    text = { Text("로컬 가사 파일(.lrc/.txt) 가져오기") },
                                    onClick = {
                                        showMoreMenu = false
                                        onImportLocalLyrics()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                    text = { Text("가사 수동 입력 / 편집") },
                                    onClick = {
                                        showMoreMenu = false
                                        showLyricsEditDialog = true
                                    }
                                )
                                if (!state.lyrics.isEmpty) {
                                    DropdownMenuItem(
                                        leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null) },
                                        text = { Text("가사 초기화") },
                                        onClick = {
                                            showMoreMenu = false
                                            onResetLyrics()
                                        }
                                    )
                                }
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                                    text = { Text("스마트 태그 자동 보완") },
                                    onClick = {
                                        showMoreMenu = false
                                        onOpenAutoTag()
                                    }
                                )
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (track == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Text("라이브러리에서 재생할 곡을 선택해주세요.")
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // 중앙 영역: DDMusic 싱크 가사 뷰 OR 제스처 지원 앨범아트 뷰
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                if (showLyricsMode) {
                    LyricsPanel(
                        track = track,
                        lyrics = state.lyrics,
                        isLoading = state.isLoadingLyrics,
                        isPlaying = state.isPlaying,
                        positionMs = state.positionMs,
                        fontSizeSp = state.lyricsFontSizeSp,
                        dspSettings = state.dspSettings,
                        onSeekTo = onSeekTo,
                        onApplyEqPreset = onApplyEqPreset,
                        onOpenEqualizer = onOpenEqualizer
                    )
                } else {
                    var dragTotal by remember { mutableFloatStateOf(0f) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(track.id) {
                                detectTapGestures(
                                    onDoubleTap = { onTogglePlayPause() }
                                )
                            }
                            .pointerInput(track.id) {
                                detectHorizontalDragGestures(
                                    onDragStart = { dragTotal = 0f },
                                    onHorizontalDrag = { _, dragAmount -> dragTotal += dragAmount },
                                    onDragEnd = {
                                        if (dragTotal < -120f) onSkipNext()
                                        else if (dragTotal > 120f) onSkipPrev()
                                    }
                                )
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(24.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            if (track.albumArtUri != null) {
                                AsyncImage(
                                    model = track.albumArtUri,
                                    contentDescription = track.album,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    Icons.Default.MusicNote,
                                    contentDescription = null,
                                    modifier = Modifier.size(96.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${track.artist} · ${track.album}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(10.dp))
                        AudioVisualizerView(
                            isPlaying = state.isPlaying,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "더블 탭: 재생/정지 · 좌우 스와이프: 곡 전환",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                        )
                    }
                }
            }

            // jetAudio+ 퀵 컨트롤 칩 (속도/피치/흔들기, A-B 반복, 슬립 타이머, EQ)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
            ) {
                AssistChip(
                    onClick = { showSpeedPitchDialog = true },
                    leadingIcon = { Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("%.2fx".format(state.playbackSpeed), style = MaterialTheme.typography.labelSmall) }
                )
                AssistChip(
                    onClick = onToggleAbRepeat,
                    label = {
                        val abLabel = when {
                            state.abRepeat.isActive -> "A-B ON"
                            state.abRepeat.pointAMs != null -> "A 설정"
                            else -> "A-B"
                        }
                        Text(abLabel, style = MaterialTheme.typography.labelSmall)
                    }
                )
                AssistChip(
                    onClick = { showSleepTimerDialog = true },
                    leadingIcon = { Icon(Icons.Default.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = {
                        val label = when {
                            state.sleepTimer.stopAfterCurrentTrack -> "곡 종료 후"
                            state.sleepTimer.remainingSeconds > 0L -> formatDuration(state.sleepTimer.remainingSeconds * 1000L)
                            else -> "타이머"
                        }
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                )
                AssistChip(
                    onClick = onOpenEqualizer,
                    label = {
                        Text(
                            if (state.dspSettings.enabled) state.dspSettings.presetName else "EQ",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                )
            }

            // 시크바 & 시간 표시
            val duration = state.durationMs.coerceAtLeast(1L)
            Slider(
                value = state.positionMs.coerceIn(0L, duration).toFloat(),
                onValueChange = { onSeekTo(it.toLong()) },
                valueRange = 0f..duration.toFloat(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatDuration(state.positionMs), style = MaterialTheme.typography.labelSmall)
                Text(formatDuration(state.durationMs), style = MaterialTheme.typography.labelSmall)
            }

            // 메인 재생 컨트롤
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onToggleShuffle) {
                    Icon(
                        Icons.Default.Shuffle,
                        contentDescription = "셔플",
                        tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onSkipPrev) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "이전 곡", modifier = Modifier.size(34.dp))
                }
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    modifier = Modifier.size(64.dp)
                ) {
                    Icon(
                        if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = "재생/일시정지",
                        modifier = Modifier.size(36.dp)
                    )
                }
                IconButton(onClick = onSkipNext) {
                    Icon(Icons.Default.SkipNext, contentDescription = "다음 곡", modifier = Modifier.size(34.dp))
                }
                IconButton(onClick = onCycleRepeat) {
                    val icon = if (state.repeatMode == RepeatMode.ONE) Icons.Default.RepeatOne else Icons.Default.Repeat
                    val tint = when (state.repeatMode) {
                        RepeatMode.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
                        RepeatMode.STOP_AFTER_CURRENT -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.primary
                    }
                    Icon(icon, contentDescription = "반복 모드", tint = tint)
                }
            }
        }
    }

    if (showLyricsSearchDialog && track != null) {
        LyricsSearchDialog(
            track = track,
            candidates = state.lyricsCandidates,
            isSearching = state.isSearchingLyrics,
            onSearch = { t, a -> onSearchLyrics(t, a) },
            onSelectCandidate = onSelectLyricsCandidate,
            onDismiss = { showLyricsSearchDialog = false }
        )
    }

    if (showLyricsEditDialog && track != null) {
        LyricsEditDialog(
            initialText = state.lyrics.rawText,
            onSave = onSaveEditedLyrics,
            onDismiss = { showLyricsEditDialog = false }
        )
    }

    if (showLyricsSyncDialog && track != null) {
        LyricsSyncDialog(
            offsetMs = state.lyrics.offsetMs,
            isSynced = state.lyrics.isSynced,
            fontSizeSp = state.lyricsFontSizeSp,
            onAdjustOffset = onAdjustLyricsOffset,
            onResetOffset = onResetLyricsOffset,
            onSaveOffsetToTag = onEmbedLyricsToTag,
            onAdjustFontSize = onAdjustLyricsFontSize,
            onDismiss = { showLyricsSyncDialog = false }
        )
    }

    if (showSpeedPitchDialog) {
        var speed by remember(state.playbackSpeed) { mutableStateOf(state.playbackSpeed) }
        var pitch by remember(state.playbackPitch) { mutableStateOf(state.playbackPitch) }
        AlertDialog(
            onDismissRequest = { showSpeedPitchDialog = false },
            title = { Text("재생 속도 · 피치 · 흔들기 제어") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("속도: %.2fx".format(speed))
                    Slider(
                        value = speed,
                        onValueChange = {
                            speed = it
                            onSetSpeedAndPitch(speed, pitch)
                        },
                        valueRange = 0.5f..2.0f
                    )
                    Text("피치(음높이): %.2fx".format(pitch))
                    Slider(
                        value = pitch,
                        onValueChange = {
                            pitch = it
                            onSetSpeedAndPitch(speed, pitch)
                        },
                        valueRange = 0.5f..2.0f
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("흔들어서 다음 곡 넘김", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = state.shakeToSkipEnabled, onCheckedChange = onSetShakeToSkip)
                    }
                    if (state.shakeToSkipEnabled) {
                        Text("흔들기 감도: ${(state.shakeSensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                        Slider(
                            value = state.shakeSensitivity,
                            onValueChange = onSetShakeSensitivity,
                            valueRange = 0f..1f
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSpeedPitchDialog = false }) { Text("닫기") }
            },
            dismissButton = {
                TextButton(onClick = {
                    speed = 1.0f
                    pitch = 1.0f
                    onSetSpeedAndPitch(1.0f, 1.0f)
                }) { Text("속도/피치 초기화") }
            }
        )
    }

    if (showSleepTimerDialog) {
        AlertDialog(
            onDismissRequest = { showSleepTimerDialog = false },
            title = { Text("슬립 타이머") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 45, 60).forEach { min ->
                        OutlinedButton(
                            onClick = {
                                onStartSleepTimer(min)
                                showSleepTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("${min}분 후 재생 정지")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            onSetSleepStopAfterCurrent()
                            showSleepTimerDialog = false
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("현재 곡이 끝나면 정지")
                    }
                    if (state.sleepTimer.isActive) {
                        TextButton(
                            onClick = {
                                onCancelSleepTimer()
                                showSleepTimerDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("타이머 해제", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSleepTimerDialog = false }) { Text("닫기") }
            }
        )
    }
}

fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "%d:%02d".format(min, sec)
}
