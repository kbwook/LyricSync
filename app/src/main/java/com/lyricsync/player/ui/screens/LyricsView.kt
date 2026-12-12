package com.lyricsync.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextDecrease
import androidx.compose.material.icons.filled.TextIncrease
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.LyricsCandidate
import com.lyricsync.player.data.model.LyricsDocument
import com.lyricsync.player.data.model.LyricsSource
import com.lyricsync.player.lyrics.LrcParser

@Composable
fun LyricsPanel(
    track: AudioTrack,
    lyrics: LyricsDocument,
    isLoading: Boolean,
    positionMs: Long,
    fontSizeSp: Float,
    onSeekTo: (Long) -> Unit,
    onOpenSearch: () -> Unit,
    onImportLocal: () -> Unit,
    onOpenEditor: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onEmbedToTag: () -> Unit,
    onResetLyrics: () -> Unit,
    onAdjustFontSize: (Float) -> Unit,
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

    Column(modifier = modifier.fillMaxSize()) {
        // 상단 가사 출처 & 빠른 도구 바
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val sourceLabel = when (lyrics.source) {
                LyricsSource.EMBEDDED_TAG -> "오디오 태그 임베딩됨"
                LyricsSource.ONLINE_LRCLIB -> "LRCLIB 온라인"
                LyricsSource.LOCAL_LRC_FILE -> "로컬 가사 파일"
                LyricsSource.MANUAL_EDIT -> "수동 편집"
                LyricsSource.CACHED_DB -> "앱 캐시"
                LyricsSource.NONE -> "가사 없음"
            }
            Text(
                text = if (lyrics.isSynced) "$sourceLabel · 싱크 가사" else sourceLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.secondary
            )

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onAdjustFontSize(-2f) }) {
                    Icon(Icons.Default.TextDecrease, contentDescription = "글자 작게")
                }
                IconButton(onClick = { onAdjustFontSize(+2f) }) {
                    Icon(Icons.Default.TextIncrease, contentDescription = "글자 크게")
                }
                if (!lyrics.isEmpty) {
                    IconButton(onClick = onEmbedToTag) {
                        Icon(
                            Icons.Default.Save,
                            contentDescription = "오디오 태그에 임베딩",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = onResetLyrics) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "가사 초기화")
                    }
                }
            }
        }

        // 가사 본문 영역
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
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
                    // DDMusic 스타일 가사 없음 3가지 폴백 UI
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "이 곡의 가사를 찾을 수 없습니다",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${track.title} - ${track.artist}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Button(onClick = onOpenSearch, modifier = Modifier.fillMaxWidth(0.8f)) {
                            Icon(Icons.Default.Search, contentDescription = null)
                            Spacer(Modifier.padding(4.dp))
                            Text("1. 온라인에서 가사 검색")
                        }
                        OutlinedButton(onClick = onImportLocal, modifier = Modifier.fillMaxWidth(0.8f)) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(Modifier.padding(4.dp))
                            Text("2. 로컬 .lrc / .txt 파일 가져오기")
                        }
                        OutlinedButton(onClick = onOpenEditor, modifier = Modifier.fillMaxWidth(0.8f)) {
                            Icon(Icons.Default.Edit, contentDescription = null)
                            Spacer(Modifier.padding(4.dp))
                            Text("3. 가사 수동 입력")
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
                                        if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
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

        // 하단 DDMusic 스타일 컨트롤러 (검색 / 로컬 / 편집 / 싱크 오프셋)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onOpenSearch) { Text("온라인 검색", style = MaterialTheme.typography.labelMedium) }
            TextButton(onClick = onImportLocal) { Text("로컬 파일", style = MaterialTheme.typography.labelMedium) }
            TextButton(onClick = onOpenEditor) { Text("편집", style = MaterialTheme.typography.labelMedium) }
            if (lyrics.isSynced) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onAdjustOffset(-500L) }) { Text("-0.5s") }
                    Text(
                        text = "%+.1fs".format(lyrics.offsetMs / 1000f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    TextButton(onClick = { onAdjustOffset(+500L) }) { Text("+0.5s") }
                }
            }
        }
    }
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
