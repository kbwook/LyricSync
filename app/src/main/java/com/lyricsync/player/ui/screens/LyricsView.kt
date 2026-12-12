package com.lyricsync.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lyricsync.player.audio.DspAudioProcessor
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.data.model.LyricsCandidate
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.lyrics.LrcParser

/**
 * 깔끔한 전체 화면 싱크 가사 패널.
 * - 상태 배지/문구 없이 가사에만 집중
 * - 가사가 없는 경우 실시간 24밴드 스펙트럼 이퀄라이저 & 프리셋 뷰를 자동 표시
 * - 검색/로컬 임포트/수동 입력/싱크 조정은 상단 더보기(⋮) 별도 메뉴에서 수행
 */
@Composable
fun LyricsPanel(
    track: AudioTrack,
    lyrics: LyricsDocument,
    isLoading: Boolean,
    isPlaying: Boolean,
    positionMs: Long,
    fontSizeSp: Float,
    dspSettings: DspSettings,
    onSeekTo: (Long) -> Unit,
    onApplyEqPreset: (String) -> Unit,
    onOpenEqualizer: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeIndex = remember(lyrics.lines, positionMs, lyrics.offsetMs) {
        if (lyrics.isSynced) LrcParser.findActiveLineIndex(lyrics.lines, positionMs, lyrics.offsetMs) else -1
    }
    val listState = rememberLazyListState()

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0 && lyrics.isSynced && !listState.isScrollInProgress) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(10.dp))
                    Text("가사를 불러오는 중...", style = MaterialTheme.typography.bodySmall)
                }
            }

            lyrics.isEmpty -> {
                // 가사가 없을 때는 이퀄라이저 시각화 화면을 기본 표시
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(24.dp))
                    AudioVisualizerView(
                        isPlaying = isPlaying,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    )
                    Spacer(Modifier.height(18.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DspAudioProcessor.PRESETS_10_BAND.keys.forEach { preset ->
                            FilterChip(
                                selected = dspSettings.enabled && dspSettings.presetName == preset,
                                onClick = { onApplyEqPreset(preset) },
                                label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onOpenEqualizer) {
                        Text("상세 이퀄라이저 & 음장 설정 열기")
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lyrics.lines) { index, line ->
                        val isActive = lyrics.isSynced && index == activeIndex
                        val textColor = when {
                            isActive -> MaterialTheme.colorScheme.primary
                            lyrics.isSynced -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
                            else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                        }
                        Text(
                            text = line.text.ifBlank { "♪" },
                            fontSize = if (isActive) (fontSizeSp + 2f).sp else fontSizeSp.sp,
                            lineHeight = (fontSizeSp + 10f).sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = textColor,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    else Color.Transparent
                                )
                                .clickable(enabled = lyrics.isSynced && line.timestampMs >= 0L) {
                                    onSeekTo((line.timestampMs - lyrics.offsetMs).coerceAtLeast(0L))
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * 별도 메뉴에서 여는 가사 싱크 오프셋 & 글꼴 크기 조절 다이얼로그.
 */
@Composable
fun LyricsSyncDialog(
    offsetMs: Long,
    isSynced: Boolean,
    fontSizeSp: Float,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onSaveOffsetToTag: () -> Unit,
    onAdjustFontSize: (Float) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("가사 싱크 · 글꼴 조절") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (isSynced) {
                    Text(
                        text = "현재 싱크 오프셋: %+.1f초".format(offsetMs / 1000f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "가사가 노래보다 느리면 (+), 빠르면 (-)로 조정하세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onAdjustOffset(-1000L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("-1.0s") }
                        OutlinedButton(onClick = { onAdjustOffset(-500L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("-0.5s") }
                        OutlinedButton(onClick = { onAdjustOffset(-100L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("-0.1s") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(onClick = { onAdjustOffset(+100L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("+0.1s") }
                        OutlinedButton(onClick = { onAdjustOffset(+500L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("+0.5s") }
                        OutlinedButton(onClick = { onAdjustOffset(+1000L) }, modifier = Modifier.weight(1f), contentPadding = PaddingValues(4.dp)) { Text("+1.0s") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(onClick = onResetOffset, modifier = Modifier.weight(1f)) { Text("오프셋 초기화") }
                        Button(
                            onClick = {
                                onSaveOffsetToTag()
                                onDismiss()
                            },
                            modifier = Modifier.weight(1.4f)
                        ) {
                            Text("오디오 태그에 반영")
                        }
                    }
                } else {
                    Text(
                        text = "타임스탬프가 있는 싱크 가사에서만 타이밍 조절이 가능합니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("가사 글꼴 크기 (${fontSizeSp.toInt()}sp)", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { onAdjustFontSize(-2f) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("A-") }
                        OutlinedButton(onClick = { onAdjustFontSize(+2f) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) { Text("A+") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )
}

@Composable
fun LyricsSearchDialog(
    track: AudioTrack,
    candidates: List<LyricsCandidate>,
    isSearching: Boolean,
    onSearch: (String, String) -> Unit,
    onSelectCandidate: (LyricsCandidate) -> Unit,
    onDismiss: () -> Unit
) {
    var titleQuery by remember(track.id) { mutableStateOf(track.title) }
    var artistQuery by remember(track.id) {
        mutableStateOf(if (track.isArtistMissing) "" else track.artist)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "온라인 가사 검색 & 버전 선택",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = titleQuery,
                    onValueChange = { titleQuery = it },
                    label = { Text("노래 제목") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = artistQuery,
                    onValueChange = { artistQuery = it },
                    label = { Text("가수 / 그룹") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { onSearch(titleQuery, artistQuery) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Search, contentDescription = null)
                    Spacer(Modifier.padding(4.dp))
                    Text("LRCLIB에서 가사 검색")
                }

                Spacer(Modifier.height(12.dp))

                if (isSearching) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                } else if (candidates.isEmpty()) {
                    Text(
                        text = "검색 결과가 없습니다. 제목이나 가수명을 간단히 입력해보세요.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 16.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(candidates) { cand ->
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectCandidate(cand)
                                        onDismiss()
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${cand.trackName} - ${cand.artistName}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        AssistChip(
                                            onClick = {
                                                onSelectCandidate(cand)
                                                onDismiss()
                                            },
                                            label = {
                                                Text(
                                                    if (cand.hasSynced) "싱크 LRC" else "일반 텍스트",
                                                    style = MaterialTheme.typography.labelSmall
                                                )
                                            }
                                        )
                                    }
                                    val preview = cand.bestLyricsText.lines()
                                        .filter { it.isNotBlank() }
                                        .take(2)
                                        .joinToString(" / ")
                                    Text(
                                        text = preview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("닫기") }
                }
            }
        }
    }
}

@Composable
fun LyricsEditDialog(
    initialText: String,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialText) { mutableStateOf(initialText) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .padding(vertical = 16.dp),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Text(
                    text = "가사 직접 편집 (태그에 임베딩)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "[00:12.30] 형식의 타임스탬프를 포함하면 실시간 스크롤됩니다.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text("여기에 가사를 입력하거나 붙여넣으세요...") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(300.dp)
                )

                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("취소") }
                    Button(onClick = {
                        onSave(text)
                        onDismiss()
                    }) {
                        Text("오디오 태그에 저장")
                    }
                }
            }
        }
    }
}
