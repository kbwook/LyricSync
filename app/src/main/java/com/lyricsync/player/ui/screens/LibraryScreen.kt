package com.lyricsync.player.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import com.lyricsync.player.data.model.PlayerDisplayMode
import com.lyricsync.player.ui.theme.AppThemeMode
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.VisibilityOff
import com.lyricsync.player.data.FolderTreeHelper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.UserPlaylist
import com.lyricsync.player.ui.LyricSyncUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: LyricSyncUiState,
    onSearchQueryChange: (String) -> Unit,
    onSelectTab: (Int) -> Unit,
    onSelectFolder: (String?) -> Unit,
    onSelectAlbum: (String?) -> Unit,
    onSelectArtist: (String?) -> Unit,
    onSelectPlaylist: (Long?) -> Unit,
    onExcludeFolders: (List<String>) -> Unit,
    onRestoreExcludedFolder: (String) -> Unit,
    onToggleAutoExcludeRecordings: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onExitApp: () -> Unit,
    onRefreshLibrary: () -> Unit,
    onPlayTracks: (List<AudioTrack>, Int) -> Unit,
    onOpenNowPlaying: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onOpenEqualizer: () -> Unit,
    onOpenAutoTag: (AudioTrack) -> Unit,
    onStartBatchAutoTag: () -> Unit,
    onStartBatchAutoTagForTracks: (List<Long>) -> Unit,
    onCancelOrDismissBatch: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onCreatePlaylistWithTracks: (String, List<Long>) -> Unit,
    onDeletePlaylist: (Long) -> Unit,
    onAddTracksToPlaylist: (Long, List<Long>) -> Unit,
    onRemoveTrackFromPlaylist: (Long, Long) -> Unit,
    onImportM3u: () -> Unit,
    onExportM3u: (UserPlaylist) -> Unit
) {
    var showToolsMenu by remember { mutableStateOf(false) }
    var showTagManagementDialog by remember { mutableStateOf(false) }
    var showExcludedFoldersDialog by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }
    var showAddTracksToPlaylistDialog by remember { mutableStateOf(false) }
    var pendingDeletePlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var pendingRemovePlaylistTrack by remember { mutableStateOf<Pair<UserPlaylist, AudioTrack>?>(null) }

    // 다중 선택 모드 (폴더 + 곡 통합 다중 선택 → 재생목록 추가 / 폴더 전용 숨김)
    var selectionMode by remember { mutableStateOf(false) }
    val selectedTrackIds = remember { mutableStateListOf<Long>() }
    val selectedFolderPaths = remember { mutableStateListOf<String>() }
    var pendingTrackIdsForPlaylist by remember { mutableStateOf<List<Long>?>(null) }

    val tabs = listOf("곡", "폴더", "앨범", "아티스트", "재생목록")

    val filteredTracks = remember(state.tracks, state.searchQuery) {
        val q = state.searchQuery.trim().lowercase()
        state.tracks.filter { track ->
            q.isBlank() ||
                track.title.lowercase().contains(q) ||
                track.artist.lowercase().contains(q) ||
                track.album.lowercase().contains(q) ||
                track.displayName.lowercase().contains(q)
        }
    }

    fun exitSelectionMode() {
        selectionMode = false
        selectedTrackIds.clear()
        selectedFolderPaths.clear()
    }

    fun toggleTrackSelection(trackId: Long) {
        if (trackId in selectedTrackIds) {
            selectedTrackIds.remove(trackId)
            if (selectedTrackIds.isEmpty() && selectedFolderPaths.isEmpty()) selectionMode = false
        } else {
            selectedTrackIds.add(trackId)
        }
    }

    fun toggleFolderSelection(folderPath: String) {
        if (folderPath in selectedFolderPaths) {
            selectedFolderPaths.remove(folderPath)
            if (selectedTrackIds.isEmpty() && selectedFolderPaths.isEmpty()) selectionMode = false
        } else {
            selectedFolderPaths.add(folderPath)
        }
    }

    fun resolveSelectedTrackIds(): List<Long> {
        val fromFolders = if (selectedFolderPaths.isEmpty()) {
            emptyList()
        } else {
            filteredTracks.filter { t ->
                val dir = FolderTreeHelper.normalize(t.folderPath)
                selectedFolderPaths.any { fp ->
                    val normFp = FolderTreeHelper.normalize(fp)
                    dir == normFp || dir.startsWith("$normFp/")
                }
            }.map { it.id }
        }
        return (fromFolders + selectedTrackIds).distinct()
    }

    // Android 시스템 뒤로가기 버튼 계층형 처리 (앱 즉시 종료 방지)
    val context = LocalContext.current
    var lastBackPressedMs by remember { mutableStateOf(0L) }
    BackHandler(enabled = true) {
        when {
            selectionMode -> exitSelectionMode()
            state.selectedLibraryTab == 1 && !state.flatFolderView -> {
                val level = FolderTreeHelper.getHierarchyLevel(filteredTracks, state.selectedFolderPath)
                if (level.canGoUp) {
                    onSelectFolder(FolderTreeHelper.parentPath(level.currentPath, level.rootPath))
                } else {
                    onSelectTab(0)
                }
            }
            state.selectedLibraryTab == 1 && state.flatFolderView && state.selectedFolderPath != null -> {
                onSelectFolder(null)
            }
            state.selectedLibraryTab == 2 && state.selectedAlbumName != null -> {
                onSelectAlbum(null)
            }
            state.selectedLibraryTab == 3 && state.selectedArtistName != null -> {
                onSelectArtist(null)
            }
            state.selectedLibraryTab == 4 && state.selectedPlaylistId != null -> {
                onSelectPlaylist(null)
            }
            state.selectedLibraryTab != 0 -> {
                onSelectTab(0)
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressedMs <= 2_000L) {
                    onExitApp()
                } else {
                    lastBackPressedMs = now
                    Toast.makeText(context, "뒤로가기를 한 번 더 누르면 종료됩니다.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        topBar = {
            if (selectionMode) {
                val totalSelected = selectedFolderPaths.size + selectedTrackIds.size
                // 폴더만 선택되고 곡은 섞이지 않은 경우에만 '숨김' 활성화
                val canHideFolders = selectedFolderPaths.isNotEmpty() && selectedTrackIds.isEmpty()
                TopAppBar(
                    title = { Text("${totalSelected}개 선택됨", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { exitSelectionMode() }) {
                            Icon(Icons.Default.Close, contentDescription = "선택 취소")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = {
                                onExcludeFolders(selectedFolderPaths.toList())
                                exitSelectionMode()
                            },
                            enabled = canHideFolders
                        ) {
                            Text("숨김")
                        }
                        TextButton(
                            onClick = {
                                val ids = resolveSelectedTrackIds()
                                if (ids.isNotEmpty()) {
                                    exitSelectionMode()
                                    onStartBatchAutoTagForTracks(ids)
                                }
                            },
                            enabled = totalSelected > 0
                        ) {
                            Text("태그 보완")
                        }
                        TextButton(
                            onClick = {
                                val ids = resolveSelectedTrackIds()
                                if (ids.isNotEmpty()) {
                                    pendingTrackIdsForPlaylist = ids
                                }
                            },
                            enabled = totalSelected > 0
                        ) {
                            Text("목록 추가")
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = { Text("LyricSync", fontWeight = FontWeight.ExtraBold) },
                    actions = {
                        IconButton(onClick = { selectionMode = true }) {
                            Icon(Icons.Default.Checklist, contentDescription = "곡 다중 선택")
                        }
                        IconButton(onClick = onOpenEqualizer) {
                            Icon(
                                Icons.Default.Equalizer,
                                contentDescription = "이퀄라이저",
                                tint = if (state.dspSettings.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box {
                            IconButton(onClick = { showToolsMenu = true }) {
                                Icon(Icons.Default.MoreVert, contentDescription = "도구 및 관리 메뉴")
                            }
                            DropdownMenu(
                                expanded = showToolsMenu,
                                onDismissRequest = { showToolsMenu = false }
                            ) {
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                    text = { Text("환경 설정 (테마 · 자동 저장 · 폴더)") },
                                    onClick = {
                                        showToolsMenu = false
                                        onOpenSettings()
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                                    text = {
                                        val suffix = if (state.missingTagCount > 0) " (${state.missingTagCount}곡 누락)" else ""
                                        Text("태그 관리 & 스마트 보완$suffix")
                                    },
                                    onClick = {
                                        showToolsMenu = false
                                        showTagManagementDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.FolderOff, contentDescription = null) },
                                    text = { Text("폴더 필터 & 제외 관리") },
                                    onClick = {
                                        showToolsMenu = false
                                        showExcludedFoldersDialog = true
                                    }
                                )
                                DropdownMenuItem(
                                    leadingIcon = { Icon(Icons.Default.Refresh, contentDescription = null) },
                                    text = { Text("라이브러리 새로고침") },
                                    onClick = {
                                        showToolsMenu = false
                                        onRefreshLibrary()
                                    }
                                )
                            }
                        }
                    }
                )
            }
        },
        bottomBar = {
            val current = state.currentTrack
            if (current != null) {
                MiniPlayerBar(
                    track = current,
                    isPlaying = state.isPlaying,
                    onClick = onOpenNowPlaying,
                    onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(current.id) },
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
            // 깔끔한 음악 검색바
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("곡, 가수, 앨범 검색...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            )

            ScrollableTabRow(selectedTabIndex = state.selectedLibraryTab, edgePadding = 8.dp) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = state.selectedLibraryTab == index,
                        onClick = {
                            onSelectTab(index)
                            exitSelectionMode()
                        },
                        text = { Text(title) }
                    )
                }
            }

            if (state.isLoadingLibrary) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (state.selectedLibraryTab == 4) {
                // 재생목록 탭: 목록 보기 또는 선택된 재생목록 상세/편집 화면
                val activePlaylist = state.playlists.find { it.id == state.selectedPlaylistId }
                if (activePlaylist == null) {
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
                                    text = "생성된 재생목록이 없습니다.\n새 재생목록을 만들거나 곡을 길게 눌러 추가하세요.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(state.playlists, key = { it.id }) { pl ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectPlaylist(pl.id) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(pl.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${pl.trackIds.size}곡 · 탭하여 편집/재생", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(onClick = { onExportM3u(pl) }) {
                                            Icon(Icons.Default.FileUpload, contentDescription = "M3U8 내보내기")
                                        }
                                        IconButton(onClick = { pendingDeletePlaylist = pl }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "삭제")
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // 재생목록 상세 & 편집 뷰 (바로 곡 추가/제거/재생)
                    val trackMap = remember(state.tracks) { state.tracks.associateBy { it.id } }
                    val plTracks = remember(activePlaylist.trackIds, trackMap) {
                        activePlaylist.trackIds.mapNotNull { trackMap[it] }
                    }
                    Column(Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            TextButton(onClick = { onSelectPlaylist(null) }) {
                                Text("← ${activePlaylist.name} (${plTracks.size}곡)", fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                OutlinedButton(onClick = { showAddTracksToPlaylistDialog = true }) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.padding(2.dp))
                                    Text("곡 추가")
                                }
                                if (plTracks.isNotEmpty()) {
                                    Button(onClick = { onPlayTracks(plTracks, 0) }) {
                                        Text("재생")
                                    }
                                }
                            }
                        }

                        if (plTracks.isEmpty()) {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("재생목록이 비어 있습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Button(onClick = { showAddTracksToPlaylistDialog = true }) {
                                        Text("+ 원하는 음원 선택해서 추가하기")
                                    }
                                }
                            }
                        } else {
                            LazyColumn(Modifier.fillMaxSize()) {
                                itemsIndexed(plTracks, key = { _, t -> t.id }) { idx, track ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.weight(1f)) {
                                            TrackRow(
                                                track = track,
                                                isCurrent = track.id == state.currentTrack?.id,
                                                selectionMode = false,
                                                isSelected = false,
                                                onClick = { onPlayTracks(plTracks, idx) },
                                                onLongClick = {},
                                                onOpenAutoTag = { onOpenAutoTag(track) }
                                            )
                                        }
                                        IconButton(onClick = { pendingRemovePlaylistTrack = activePlaylist to track }) {
                                            Icon(Icons.Default.Close, contentDescription = "목록에서 제거", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (showAddTracksToPlaylistDialog) {
                        AddTracksToPlaylistDialog(
                            playlistName = activePlaylist.name,
                            allTracks = state.tracks,
                            existingTrackIds = activePlaylist.trackIds.toSet(),
                            onConfirmAdd = { ids -> onAddTracksToPlaylist(activePlaylist.id, ids) },
                            onDismiss = { showAddTracksToPlaylistDialog = false }
                        )
                    }
                }
            } else if (filteredTracks.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("표시할 음원 파일이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                when (state.selectedLibraryTab) {
                    0 -> {
                        // 곡 탭
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                                TrackRow(
                                    track = track,
                                    isCurrent = track.id == state.currentTrack?.id,
                                    selectionMode = selectionMode,
                                    isSelected = track.id in selectedTrackIds,
                                    onClick = {
                                        if (selectionMode) toggleTrackSelection(track.id)
                                        else onPlayTracks(filteredTracks, index)
                                    },
                                    onLongClick = {
                                        selectionMode = true
                                        if (track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                    },
                                    onOpenAutoTag = { onOpenAutoTag(track) },
                                    onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(track.id) }
                                )
                            }
                        }
                    }

                    1 -> {
                        // 폴더 탭: 기본 계층형(Hierarchy) 트리 vs 옵션 전체 폴더 풀어서 보기(Flat)
                        // 개별 폴더 아이콘 없이 길게 누르기 / 다중 선택 모드로 폴더·곡 통합 선택 지원
                        if (state.flatFolderView) {
                            val folderMap = remember(filteredTracks) {
                                filteredTracks.groupBy { it.folderPath.ifBlank { "Root" } }
                            }
                            val activeFolder = state.selectedFolderPath
                            if (activeFolder == null || activeFolder !in folderMap) {
                                val entries = folderMap.entries.sortedBy { it.key }
                                LazyColumn(modifier = Modifier.fillMaxSize()) {
                                    items(entries, key = { it.key }) { (folderPath, list) ->
                                        val folderName = list.firstOrNull()?.folderName ?: folderPath
                                        SelectableGroupRow(
                                            icon = Icons.Default.Folder,
                                            title = folderName,
                                            subtitle = "${list.size}곡 · $folderPath",
                                            selectionMode = selectionMode,
                                            isSelected = folderPath in selectedFolderPaths,
                                            onClick = {
                                                if (selectionMode) toggleFolderSelection(folderPath)
                                                else onSelectFolder(folderPath)
                                            },
                                            onLongClick = {
                                                selectionMode = true
                                                if (folderPath !in selectedFolderPaths) selectedFolderPaths.add(folderPath)
                                            }
                                        )
                                    }
                                }
                            } else {
                                val folderTracks = folderMap[activeFolder].orEmpty()
                                Column(Modifier.fillMaxSize()) {
                                    SubListHeader(
                                        title = folderTracks.firstOrNull()?.folderName.orEmpty(),
                                        count = folderTracks.size,
                                        onBack = {
                                            onSelectFolder(null)
                                            exitSelectionMode()
                                        }
                                    )
                                    LazyColumn(Modifier.fillMaxSize()) {
                                        itemsIndexed(folderTracks, key = { _, t -> t.id }) { idx, track ->
                                            TrackRow(
                                                track = track,
                                                isCurrent = track.id == state.currentTrack?.id,
                                                selectionMode = selectionMode,
                                                isSelected = track.id in selectedTrackIds,
                                                onClick = {
                                                    if (selectionMode) toggleTrackSelection(track.id)
                                                    else onPlayTracks(folderTracks, idx)
                                                },
                                                onLongClick = {
                                                    selectionMode = true
                                                    if (track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                                },
                                                onOpenAutoTag = { onOpenAutoTag(track) },
                                                onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(track.id) }
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // 기본값: 계층형(Hierarchy) 폴더 트리 탐색 (폴더 + 곡 동시 다중 선택 지원)
                            val level = remember(filteredTracks, state.selectedFolderPath) {
                                FolderTreeHelper.getHierarchyLevel(filteredTracks, state.selectedFolderPath)
                            }
                            Column(Modifier.fillMaxSize()) {
                                if (level.canGoUp) {
                                    val parent = FolderTreeHelper.parentPath(level.currentPath, level.rootPath)
                                    val currentFolderName = level.currentPath.substringAfterLast('/').ifBlank { level.currentPath }
                                    val totalInSubtree = level.directTracks.size + level.childFolders.sumOf { it.totalTrackCount }
                                    SubListHeader(
                                        title = currentFolderName,
                                        count = totalInSubtree,
                                        onBack = {
                                            onSelectFolder(parent)
                                            exitSelectionMode()
                                        }
                                    )
                                }
                                LazyColumn(Modifier.fillMaxSize()) {
                                    items(level.childFolders, key = { "dir:${it.fullPath}" }) { node ->
                                        SelectableGroupRow(
                                            icon = Icons.Default.Folder,
                                            title = node.name,
                                            subtitle = "${node.totalTrackCount}곡",
                                            selectionMode = selectionMode,
                                            isSelected = node.fullPath in selectedFolderPaths,
                                            onClick = {
                                                if (selectionMode) toggleFolderSelection(node.fullPath)
                                                else onSelectFolder(node.fullPath)
                                            },
                                            onLongClick = {
                                                selectionMode = true
                                                if (node.fullPath !in selectedFolderPaths) selectedFolderPaths.add(node.fullPath)
                                            }
                                        )
                                    }
                                    itemsIndexed(level.directTracks, key = { _, t -> "trk:${t.id}" }) { idx, track ->
                                        TrackRow(
                                            track = track,
                                            isCurrent = track.id == state.currentTrack?.id,
                                            selectionMode = selectionMode,
                                            isSelected = track.id in selectedTrackIds,
                                            onClick = {
                                                if (selectionMode) toggleTrackSelection(track.id)
                                                else onPlayTracks(level.directTracks, idx)
                                            },
                                            onLongClick = {
                                                selectionMode = true
                                                if (track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                            },
                                            onOpenAutoTag = { onOpenAutoTag(track) },
                                            onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(track.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // 앨범 탭 (선택한 앨범 상태 유지)
                        val albumMap = remember(filteredTracks) {
                            filteredTracks.groupBy { it.album.ifBlank { "알 수 없는 앨범" } }
                        }
                        val activeAlbum = state.selectedAlbumName
                        if (activeAlbum == null || activeAlbum !in albumMap) {
                            val albums = albumMap.entries.sortedBy { it.key }
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(albums, key = { it.key }) { (album, list) ->
                                    GroupRowWithActions(
                                        icon = Icons.Default.Album,
                                        title = album,
                                        subtitle = "${list.firstOrNull()?.artist.orEmpty()} · ${list.size}곡",
                                        albumArtUri = list.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                        showAlbumArt = true,
                                        onClick = { onSelectAlbum(album) },
                                        onAddGroupToPlaylist = { pendingTrackIdsForPlaylist = list.map { it.id } }
                                    )
                                }
                            }
                        } else {
                            val albumTracks = albumMap[activeAlbum].orEmpty()
                            Column(Modifier.fillMaxSize()) {
                                SubListHeader(
                                    title = activeAlbum,
                                    count = albumTracks.size,
                                    onBack = {
                                        onSelectAlbum(null)
                                        exitSelectionMode()
                                    },
                                    onAddAllToPlaylist = { pendingTrackIdsForPlaylist = albumTracks.map { it.id } }
                                )
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(albumTracks, key = { _, t -> t.id }) { idx, track ->
                                        TrackRow(
                                            track = track,
                                            isCurrent = track.id == state.currentTrack?.id,
                                            selectionMode = selectionMode,
                                            isSelected = track.id in selectedTrackIds,
                                            onClick = {
                                                if (selectionMode) toggleTrackSelection(track.id)
                                                else onPlayTracks(albumTracks, idx)
                                            },
                                            onLongClick = {
                                                selectionMode = true
                                                if (track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                            },
                                            onOpenAutoTag = { onOpenAutoTag(track) },
                                            onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(track.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    3 -> {
                        // 아티스트 탭 (선택한 아티스트 상태 유지)
                        val artistMap = remember(filteredTracks) {
                            filteredTracks.groupBy { it.artist.ifBlank { "알 수 없는 아티스트" } }
                        }
                        val activeArtist = state.selectedArtistName
                        if (activeArtist == null || activeArtist !in artistMap) {
                            val artists = artistMap.entries.sortedBy { it.key }
                            LazyColumn(Modifier.fillMaxSize()) {
                                items(artists, key = { it.key }) { (artist, list) ->
                                    GroupRowWithActions(
                                        icon = Icons.Default.Person,
                                        title = artist,
                                        subtitle = "${list.size}곡",
                                        albumArtUri = list.firstOrNull { it.albumArtUri != null }?.albumArtUri,
                                        showAlbumArt = true,
                                        onClick = { onSelectArtist(artist) },
                                        onAddGroupToPlaylist = { pendingTrackIdsForPlaylist = list.map { it.id } }
                                    )
                                }
                            }
                        } else {
                            val artistTracks = artistMap[activeArtist].orEmpty()
                            Column(Modifier.fillMaxSize()) {
                                SubListHeader(
                                    title = activeArtist,
                                    count = artistTracks.size,
                                    onBack = {
                                        onSelectArtist(null)
                                        exitSelectionMode()
                                    },
                                    onAddAllToPlaylist = { pendingTrackIdsForPlaylist = artistTracks.map { it.id } }
                                )
                                LazyColumn(Modifier.fillMaxSize()) {
                                    itemsIndexed(artistTracks, key = { _, t -> t.id }) { idx, track ->
                                        TrackRow(
                                            track = track,
                                            isCurrent = track.id == state.currentTrack?.id,
                                            selectionMode = selectionMode,
                                            isSelected = track.id in selectedTrackIds,
                                            onClick = {
                                                if (selectionMode) toggleTrackSelection(track.id)
                                                else onPlayTracks(artistTracks, idx)
                                            },
                                            onLongClick = {
                                                selectionMode = true
                                                if (track.id !in selectedTrackIds) selectedTrackIds.add(track.id)
                                            },
                                            onOpenAutoTag = { onOpenAutoTag(track) },
                                            onAddToPlaylist = { pendingTrackIdsForPlaylist = listOf(track.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ==================== 다이얼로그 모음 ====================

    pendingDeletePlaylist?.let { targetPl ->
        AlertDialog(
            onDismissRequest = { pendingDeletePlaylist = null },
            title = { Text("재생목록 삭제") },
            text = {
                Text("'${targetPl.name}' 재생목록(${targetPl.trackIds.size}곡)을 삭제할까요?\n기기 내 음원 파일은 삭제되지 않습니다.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeletePlaylist(targetPl.id)
                        pendingDeletePlaylist = null
                    }
                ) {
                    Text("삭제", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeletePlaylist = null }) { Text("취소") }
            }
        )
    }

    pendingRemovePlaylistTrack?.let { (targetPl, targetTrack) ->
        AlertDialog(
            onDismissRequest = { pendingRemovePlaylistTrack = null },
            title = { Text("재생목록에서 곡 제거") },
            text = {
                Text("'${targetTrack.title}' 곡을 '${targetPl.name}' 재생목록에서 제거할까요?")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onRemoveTrackFromPlaylist(targetPl.id, targetTrack.id)
                        pendingRemovePlaylistTrack = null
                    }
                ) {
                    Text("제거", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemovePlaylistTrack = null }) { Text("취소") }
            }
        )
    }

    if (showTagManagementDialog) {
        TagManagementDialog(
            tracks = state.tracks,
            onAutoTagTrack = onOpenAutoTag,
            onStartBatchAutoTag = onStartBatchAutoTag,
            onDismiss = { showTagManagementDialog = false }
        )
    }

    if (showExcludedFoldersDialog) {
        ExcludedFoldersDialog(
            excludedFolders = state.excludedFolders,
            autoExcludeRecordings = state.autoExcludeRecordings,
            onToggleAutoExcludeRecordings = onToggleAutoExcludeRecordings,
            onRestoreFolder = onRestoreExcludedFolder,
            onDismiss = { showExcludedFoldersDialog = false }
        )
    }

    val pendingIds = pendingTrackIdsForPlaylist
    if (pendingIds != null) {
        SaveTracksToPlaylistDialog(
            selectedCount = pendingIds.size,
            playlists = state.playlists,
            onCreateNewPlaylist = { name ->
                onCreatePlaylistWithTracks(name, pendingIds)
                exitSelectionMode()
            },
            onAddToExistingPlaylist = { plId ->
                onAddTracksToPlaylist(plId, pendingIds)
                exitSelectionMode()
            },
            onDismiss = { pendingTrackIdsForPlaylist = null }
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

    val batch = state.batchProgress
    if (batch.isRunning || batch.completedMessage != null) {
        AlertDialog(
            onDismissRequest = { if (!batch.isRunning) onCancelOrDismissBatch() },
            title = { Text(if (batch.isRunning) "일괄 태그·가사 자동 보완 중" else "일괄 보완 완료") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (batch.isRunning) {
                        val progress = if (batch.totalCount > 0) batch.processedCount.toFloat() / batch.totalCount.toFloat() else 0f
                        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        Text("${batch.processedCount} / ${batch.totalCount}곡 처리 중", fontWeight = FontWeight.SemiBold)
                        Text(batch.currentTrackTitle, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("태그 기록: ${batch.taggedCount}곡 · 가사 임베딩: ${batch.lyricsEmbeddedCount}곡", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    } else {
                        Text(batch.completedMessage.orEmpty())
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onCancelOrDismissBatch) {
                    Text(if (batch.isRunning) "중단" else "확인")
                }
            }
        )
    }
}

@Composable
private fun SubListHeader(
    title: String,
    count: Int,
    onBack: () -> Unit,
    onAddAllToPlaylist: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        TextButton(onClick = onBack) {
            Text("← $title (${count}곡)", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onAddAllToPlaylist != null) {
            IconButton(onClick = onAddAllToPlaylist) {
                Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "전체 곡을 재생목록에 추가")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SelectableGroupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (selectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onClick() })
        }
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        Column(modifier = Modifier.weight(1f)) {
            HoldToScrollText(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                enableHoldAutoScroll = false
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrackRow(
    track: AudioTrack,
    isCurrent: Boolean,
    selectionMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onOpenAutoTag: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null
) {
    var showMenu by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (selectionMode) {
            Checkbox(checked = isSelected, onCheckedChange = { onClick() })
        }

        AlbumArtBox(
            albumArtUri = track.albumArtUri,
            contentDescription = track.album,
            iconSize = 24.dp,
            cornerRadius = 10.dp,
            modifier = Modifier.size(48.dp)
        )

        Column(modifier = Modifier.weight(1f)) {
            HoldToScrollText(
                text = track.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                enableHoldAutoScroll = false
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

        if (!selectionMode && (onOpenAutoTag != null || onAddToPlaylist != null)) {
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "곡 메뉴",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false }
                ) {
                    if (onOpenAutoTag != null) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.AutoFixHigh, contentDescription = null) },
                            text = { Text("곡 정보 · 스마트 태그 보완") },
                            onClick = {
                                showMenu = false
                                onOpenAutoTag()
                            }
                        )
                    }
                    if (onAddToPlaylist != null) {
                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = null) },
                            text = { Text("재생목록에 추가") },
                            onClick = {
                                showMenu = false
                                onAddToPlaylist()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GroupRowWithActions(
    icon: ImageVector,
    title: String,
    subtitle: String,
    albumArtUri: Uri? = null,
    showAlbumArt: Boolean = false,
    onClick: () -> Unit,
    onAddGroupToPlaylist: () -> Unit,
    onExcludeFolder: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (showAlbumArt) {
            AlbumArtBox(
                albumArtUri = albumArtUri,
                contentDescription = title,
                iconSize = 24.dp,
                cornerRadius = 10.dp,
                fallbackIcon = icon,
                modifier = Modifier.size(48.dp)
            )
        } else {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(30.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            HoldToScrollText(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                enableHoldAutoScroll = false
            )
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = onAddGroupToPlaylist) {
            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "재생목록에 추가", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (onExcludeFolder != null) {
            IconButton(onClick = onExcludeFolder) {
                Icon(Icons.Default.VisibilityOff, contentDescription = "폴더 숨기기", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MiniPlayerBar(
    track: AudioTrack,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit
) {
    // 시스템 하단 내비게이션 바까지 배경이 자연스럽게 이어지고, 버튼은 바 위로 안전하게 배치
    Surface(
        tonalElevation = 8.dp,
        shadowElevation = 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AlbumArtBox(
                albumArtUri = track.albumArtUri,
                contentDescription = track.album,
                iconSize = 22.dp,
                cornerRadius = 8.dp,
                modifier = Modifier.size(44.dp)
            )

            Column(modifier = Modifier.weight(1f)) {
                HoldToScrollText(
                    text = track.title,
                    fontWeight = FontWeight.SemiBold,
                    enableHoldAutoScroll = true
                )
                Text(
                    track.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(onClick = onAddToPlaylist) {
                Icon(
                    Icons.AutoMirrored.Filled.PlaylistAdd,
                    contentDescription = "현재 곡을 재생목록에 추가",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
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

/**
 * 자켓 이미지가 없거나 MediaStore 더미 URI 로드 실패 시에도
 * 음원을 상징하는 세련된 음표 아이콘이 항상 선명하게 표시되는 공통 앨범아트 박스.
 */
@Composable
fun AlbumArtBox(
    albumArtUri: Uri?,
    contentDescription: String?,
    iconSize: Dp,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    fallbackIcon: ImageVector = Icons.Default.MusicNote
) {
    val bgBrush = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            MaterialTheme.colorScheme.surfaceVariant
        )
    )
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(bgBrush),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = fallbackIcon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(iconSize)
        )
        if (albumArtUri != null) {
            AsyncImage(
                model = albumArtUri,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
