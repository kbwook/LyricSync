package com.lyricsync.player.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.MetadataCandidate
import com.lyricsync.player.data.model.MetadataSource

@Composable
fun AutoTagDialog(
    track: AudioTrack,
    candidates: List<MetadataCandidate>,
    isSearching: Boolean,
    onSearch: (String) -> Unit,
    onApply: (MetadataCandidate, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var searchText by remember(track.id) {
        mutableStateOf(track.displayName.substringBeforeLast('.'))
    }
    var editTitle by remember(track.id) { mutableStateOf(track.title) }
    var editArtist by remember(track.id) { mutableStateOf(if (track.isArtistMissing) "" else track.artist) }
    var editAlbum by remember(track.id) { mutableStateOf(if (track.isAlbumMissing) "" else track.album) }
    var editYear by remember(track.id) { mutableStateOf(track.year) }
    var editGenre by remember(track.id) { mutableStateOf(track.genre) }
    var selectedArtworkUrl by remember(track.id) { mutableStateOf<String?>(null) }
    var autoFetchLyricsAfter by remember { mutableStateOf(true) }

    // 첫 번째 고신뢰도 후보가 도착하면 입력 필드에 자동 프리필
    LaunchedEffect(candidates) {
        val best = candidates.firstOrNull()
        if (best != null && (editArtist.isBlank() || track.isTitleLikeFilename)) {
            editTitle = best.title
            editArtist = best.artist
            if (best.album.isNotBlank()) editAlbum = best.album
            if (best.year.isNotBlank()) editYear = best.year
            if (best.genre.isNotBlank()) editGenre = best.genre
            if (!best.artworkUrl.isNullOrBlank()) selectedArtworkUrl = best.artworkUrl
        }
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.AutoFixHigh, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "스마트 태그 자동 보완",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = "파일명: ${track.displayName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(Modifier.height(10.dp))

                // 인터넷 재검색 입력창
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    label = { Text("인터넷 메타데이터 검색어") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { onSearch(searchText) }) {
                            Icon(Icons.Default.Search, contentDescription = "검색")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(10.dp))

                if (isSearching) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(strokeWidth = 2.dp)
                        Spacer(Modifier.padding(6.dp))
                        Text("파일명 분석 및 인터넷 검색 중...", style = MaterialTheme.typography.bodySmall)
                    }
                } else if (candidates.isNotEmpty()) {
                    Text(
                        text = "추천 후보 (탭하여 적용)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.height(6.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 170.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(candidates) { cand ->
                            val badge = when (cand.source) {
                                MetadataSource.FILENAME_HEURISTIC -> "파일명 유추"
                                MetadataSource.ITUNES_SEARCH -> "iTunes"
                                MetadataSource.MUSICBRAINZ -> "MusicBrainz"
                                MetadataSource.MANUAL -> "직접 입력"
                            }
                            Card(
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        editTitle = cand.title
                                        editArtist = cand.artist
                                        editAlbum = cand.album
                                        editYear = cand.year
                                        editGenre = cand.genre
                                        selectedArtworkUrl = cand.artworkUrl
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cand.title.ifBlank { "(제목 없음)" },
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf(cand.artist, cand.album)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" · ")
                                                .ifBlank { "아티스트/앨범 정보 없음" },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    AssistChip(
                                        onClick = {
                                            editTitle = cand.title
                                            editArtist = cand.artist
                                            editAlbum = cand.album
                                            editYear = cand.year
                                            editGenre = cand.genre
                                        },
                                        label = { Text("$badge ${cand.confidence}%", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // 최종 태그 편집 폼
                OutlinedTextField(
                    value = editTitle,
                    onValueChange = { editTitle = it },
                    label = { Text("노래 제목") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = editArtist,
                    onValueChange = { editArtist = it },
                    label = { Text("가수 / 그룹") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editAlbum,
                        onValueChange = { editAlbum = it },
                        label = { Text("앨범") },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f)
                    )
                    OutlinedTextField(
                        value = editYear,
                        onValueChange = { editYear = it },
                        label = { Text("연도") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Checkbox(
                        checked = autoFetchLyricsAfter,
                        onCheckedChange = { autoFetchLyricsAfter = it }
                    )
                    Text(
                        text = "태그 저장 후 가사 자동 탐색 및 태그 임베딩",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("취소") }
                    Button(
                        onClick = {
                            onApply(
                                MetadataCandidate(
                                    title = editTitle.trim(),
                                    artist = editArtist.trim(),
                                    album = editAlbum.trim(),
                                    albumArtist = editArtist.trim(),
                                    year = editYear.trim(),
                                    genre = editGenre.trim(),
                                    artworkUrl = selectedArtworkUrl,
                                    source = MetadataSource.MANUAL,
                                    confidence = 100
                                ),
                                autoFetchLyricsAfter
                            )
                        },
                        enabled = editTitle.isNotBlank()
                    ) {
                        Text("오디오 태그에 저장")
                    }
                }
            }
        }
    }
}
