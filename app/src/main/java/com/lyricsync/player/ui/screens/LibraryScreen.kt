package com.lyricsync.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import com.lyricsync.player.data.model.UserPlaylist
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.ui.LyricSyncUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LyricSyncUiState,
    onSearchQueryChange: (String) -> Unit,
    onRefreshLibrary: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAutoTag: (AudioTrack) -> Unit,
    onStartBatchAutoTag: () -> Unit,
    onCancelOrDismissBatch: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTrackToPlaylist: (Long, AudioTrack) -> Unit,
    onPlayPlaylist: (UserPlaylist) -> Unit,
    onImportM3u: () -> Unit,
    onExportM3u: (UserPlaylist) -> Unit,
    onOpenNetwork: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var onlyMissingTags by remember { mutableStateOf(false) }
    var selectedFolder by remember { mutableStateOf<String?>(null) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var trackToAddToPlaylist by remember { mutableStateOf<AudioTrack?>(null) }

    val tabs = listOf("곡", "폴더", "앨범", "아티스트", "재생목록")

    val filteredTracks = remember(state.tracks, state.searchQuery, onlyMissingTags) {
        val q = state.searchQuery.trim().lowercase()
        state.tracks.filter { track ->
            val matchesQuery = q.isBlank() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q) ||
                track.displayName.lowercase().contains(q)
            val matchesTagFilter = !onlyMissingTags || track.hasMissingBasicTags
            matchesQuery && matchesTagFilter
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text("LyricSync", fontWeight = FontWeight.ExtraBold)
                },
                actions = {
                    IconButton(onClick = onOpenNetwork) {
                        Icon(
                            Icons.Default.Cloud,
                            contentDescription = "네트워크 & Wi-Fi 전송",
                            tint = if (state.wifiServerRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onOpenEqualizer) {
                        Icon(
                            Icons.Default.Equalizer,
                            contentDescription = "이퀄라이저",
                            tint = if (state.dspSettings.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    IconButton(onClick = onRefreshLibrary) {
                        Icon(Icons.Default.Refresh, contentDescription = "라이브러리 새로고침")
                    }
                }
            )
        },
        bottomBar = {
            val current = state.currentTrack
            if (current != null) {
                MiniPlayerBar(
                    track = current,
                    isPlaying = state.isPlaying,
                    onClick = onOpenNowPlaying,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipNext = onSkipNext
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 검색바 + 누락 태그 필터 칩
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("곡, 가수, 앨범, 파일명 검색...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            )

            if (state.missingTagCount > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = onlyMissingTags,
                        onClick = { onlyMissingTags = !onlyMissingTags },
                        leadingIcon = {
                            Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("태그 누락 (${state.missingTagCount}곡)") }
                    )
                    androidx.compose.material3.AssistChip(
                        onClick = onStartBatchAutoTag,
                        label = { Text("일괄 태그+가사 보완") }
                    )
                }
            }

            ScrollableTabRow(selectedTabIndex = selectedTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = {
                            selectedTab = index
                            selectedFolder = null
                        },
                        text = { Text(title) }
                    )
                }
            }

            if (state.isLoadingLibrary) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (selectedTab == 4) {
                // Phase 3: 사용자 재생목록 + M3U/M3U8 가져오기·내보내기
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showCreatePlaylistDialog = true },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(Modifier.padding(3.dp))
                            Text("새 재생목록")
                        }
                        OutlinedButton(
                            onClick = onImportM3u,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.FileDownload, contentDescription = null)
                            Spacer(Modifier.padding(3.dp))
                            Text("M3U 가져오기")
                        }
                    }

                    if (state.playlists.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(
                                text = "생성된 재생목록이 없습니다.\n새 재생목록을 만들거나 M3U 파일을 가져오세요.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(state.playlists, key = { it.id }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onPlayPlaylist(pl) }
                                        .padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${pl.trackIds.size}곡", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { onExportM3u(pl) }) {
                                        Icon(Icons.Default.FileUpload, contentDescription = "M3U8 내보내기")
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "삭제")
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (filteredTracks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "표시할 오디오 파일이 없습니다.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                when (selectedTab) {
                    0 -> {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == state.currentTrack?.id,
                                    onClick = { onPlayTracks(filteredTracks, index) },
                                    onAutoTagClick = { onOpenAutoTag(track) },
                                    onAddToPlaylistClick = { trackToAddToPlaylist = track }
                                )
                            }
                        }
                    }

                    1 -> {
                        // jetAudio+ 스타일 폴더 브라우저
                        val folderMap = remember(filteredTracks) {
                            filteredTracks.groupBy { it.folderPath.ifBlank { "Root" } }
                        }
                        val activeFolder = selectedFolder
                        if (activeFolder == null) {
                            val entries = folderMap.entries.sortedBy { it.key }
                            LazyColumn(modifier = Modifier.fillMaxSize()) {
                                items(entries, key = { it.key }) { (folderPath, list) ->
                                    val folderName = list.firstOrNull()?.folderName ?: folderPath
                                    GroupRow(
                                        icon = Icons.Default.Folder,
                                        title = folderName,
                                        subtitle = "${list.size}곡 · $folderPath",
                                        onClick = { selectedFolder = folderPath }
                                    )
                                }
                            }
                        } else {
                            val folderTracks = folderMap[activeFolder].orEmpty()
                            Column(Modifier.fillMaxSize()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedFolder = null }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "← 폴더 목록으로 (${folderTracks.firstOrNull()?.folderName.orEmpty()})",
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(folderTracks, key = { _, t -> t.id }) { idx, track ->
                                        TrackRow(
                                            track = track,
                                            isCurrent = track.id == state.currentTrack?.id,
                                            onClick = { onPlayTracks(folderTracks, idx) },
                                            onAutoTagClick = { onOpenAutoTag(track) },
                                            onAddToPlaylistClick = { trackToAddToPlaylist = track }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        val albums = remember(filteredTracks) {
                            filteredTracks.groupBy { it.album.ifBlank { "알 수 없는 앨범" } }.entries.sortedBy { it.key }
                        }
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(albums, key = { it.key }) { (album, list) ->
                                GroupRow(
                                    icon = Icons.Default.Album,
                                    title = album,
                                    subtitle = "${list.firstOrNull()?.artist.orEmpty()} · ${list.size}곡",
                                    onClick = { onPlayTracks(list, 0) }
                                )
                            }
                        }
                    }

                    3 -> {
                        val artists = remember(filteredTracks) {
                            filteredTracks.groupBy { it.artist.ifBlank { "알 수 없는 아티스트" } }.entries.sortedBy { it.key }
                        }
                        LazyColumn(Modifier.fillMaxSize()) {
                            items(artists, key = { it.key }) { (artist, list) ->
                                GroupRow(
                                    icon = Icons.Default.Person,
                                    title = artist,
                                    subtitle = "${list.size}곡",
                                    onClick = { onPlayTracks(list, 0) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val batch = state.batchProgress
    if (batch.isRunning || batch.completedMessage != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (!batch.isRunning) onCancelOrDismissBatch() },
            title = {
                Text(if (batch.isRunning) "일괄 태그·가사 자동 보완 중" else "일괄 보완 완료")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (batch.isRunning) {
                        val progress = if (batch.totalCount > 0) {
                            batch.processedCount.toFloat() / batch.totalCount.toFloat()
                        } else 0f
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Text(
                            text = "${batch.processedCount} / ${batch.totalCount}곡 처리 중",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = batch.currentTrackTitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "태그 기록: ${batch.taggedCount}곡 · 가사 임베딩: ${batch.lyricsEmbeddedCount}곡",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Text(batch.completedMessage.orEmpty())
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = onCancelOrDismissBatch) {
                    Text(if (batch.isRunning) "중단" else "확인")
                }
            }
        )
    }
    if (showCreatePlaylistDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreatePlaylistDialog = false },
            title = { Text("새 재생목록 만들기") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("재생목록 이름") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onCreatePlaylist(name)
                        showCreatePlaylistDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("생성") }
            },
            dismissButton = {
                TextButton(onClick = { showCreatePlaylistDialog = false }) { Text("취소") }
            }
        )
    }

    val pendingTrack = trackToAddToPlaylist
    if (pendingTrack != null) {
        AlertDialog(
            onDismissRequest = { trackToAddToPlaylist = null },
            title = { Text("재생목록에 추가") },
            text = {
                if (state.playlists.isEmpty()) {
                    Text("먼저 '재생목록' 탭에서 새 재생목록을 만들어 주세요.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.playlists.forEach { pl ->
                            OutlinedButton(
                                onClick = {
                                    onAddTrackToPlaylist(pl.id, pendingTrack)
                                    trackToAddToPlaylist = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${pl.name} (${pl.trackIds.size}곡)")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { trackToAddToPlaylist = null }) { Text("닫기") }
            }
        )
    }
}

@Composable
private fun TrackRow(
    track: AudioTrack,
    isCurrent: Boolean,
    onClick: () -> Unit,
    onAutoTagClick: () -> Unit,
    onAddToPlaylistClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (track.albumArtUri != null) {
                AsyncImage(
                    model = track.albumArtUri,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(track.artist, track.formatLabel, formatDuration(track.durationMs))
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(onClick = onAddToPlaylistClick) {
            Icon(
                Icons.AutoMirrored.Filled.PlaylistAdd,
                contentDescription = "재생목록에 추가",
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
            )
        }

        IconButton(onClick = onAutoTagClick) {
            Icon(
                Icons.Default.AutoFixHigh,
                contentDescription = "스마트 태그 보완",
                tint = if (track.hasMissingBasicTags) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun GroupRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(32.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MiniPlayerBar(
    track: AudioTrack,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit
) {
    Surface(
        tonalElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (track.albumArtUri != null) {
                    AsyncImage(
                        model = track.albumArtUri,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onTogglePlayPause) {
                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "재생/일시정지")
            }
            IconButton(onClick = onSkipNext) {
                Icon(Icons.Default.SkipNext, contentDescription = "다음 곡")
            }
        }
    }
}
