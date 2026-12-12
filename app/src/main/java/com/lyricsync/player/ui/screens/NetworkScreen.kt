package com.lyricsync.player.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lyricsync.player.data.db.NetworkServerEntity
import com.lyricsync.player.network.WebDavEntry

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkScreen(
    servers: List<NetworkServerEntity>,
    activeServer: NetworkServerEntity?,
    currentPathUrl: String?,
    entries: List<WebDavEntry>,
    isLoadingEntries: Boolean,
    wifiServerRunning: Boolean,
    wifiServerUrl: String?,
    onToggleWifiServer: (Boolean) -> Unit,
    onAddServer: (String, String, String, String) -> Unit,
    onDeleteServer: (Long) -> Unit,
    onOpenServer: (NetworkServerEntity) -> Unit,
    onOpenDirectory: (WebDavEntry) -> Unit,
    onStreamEntry: (WebDavEntry) -> Unit,
    onCloseBrowser: () -> Unit,
    onBack: () -> Unit
) {
    var showAddServerDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(activeServer?.name ?: "네트워크 & Wi-Fi 전송")
                },
                navigationIcon = {
                    IconButton(onClick = {
                        if (activeServer != null) onCloseBrowser() else onBack()
                    }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    if (activeServer == null) {
                        IconButton(onClick = { showAddServerDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = "WebDAV 서버 추가")
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (activeServer == null) {
                // 1. Wi-Fi 파일 전송 내장 HTTP 서버 카드
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                Text("Wi-Fi 파일 전송 (웹 브라우저)", fontWeight = FontWeight.Bold)
                            }
                            Switch(checked = wifiServerRunning, onCheckedChange = onToggleWifiServer)
                        }
                        Text(
                            text = if (wifiServerRunning && !wifiServerUrl.isNullOrBlank()) {
                                "PC 웹 브라우저에서 접속하세요: $wifiServerUrl"
                            } else {
                                "같은 Wi-Fi의 PC에서 폰의 음원을 브라우저로 조회·다운로드합니다."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (wifiServerRunning) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // 2. WebDAV 네트워크 서버 목록
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("WebDAV 네트워크 서버 (NAS / 클라우드)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = { showAddServerDialog = true }) { Text("+ 서버 추가") }
                }

                if (servers.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "등록된 WebDAV 서버가 없습니다.\n우측 상단 '+' 버튼으로 NAS/WebDAV 주소를 추가하세요.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(servers, key = { it.id }) { srv ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenServer(srv) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Cloud, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(srv.name, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            srv.baseUrl,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(onClick = { onDeleteServer(srv.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "삭제")
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // WebDAV 원격 폴더/오디오 파일 탐색 뷰
                Text(
                    text = currentPathUrl.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (isLoadingEntries) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                } else if (entries.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("폴더가 비어 있거나 오디오 파일이 없습니다.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(entries, key = { it.fullUrl }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (entry.isDirectory) onOpenDirectory(entry) else onStreamEntry(entry)
                                    }
                                    .padding(vertical = 10.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = if (entry.isDirectory) Icons.Default.Folder else Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = if (entry.isDirectory) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                    if (!entry.isDirectory && entry.contentLength > 0) {
                                        val mb = entry.contentLength / (1024f * 1024f)
                                        Text("%.1f MB · 스트리밍 재생".format(mb), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddServerDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("http://") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddServerDialog = false },
            title = { Text("WebDAV 서버 추가") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("서버 이름 (예: 우리집 NAS)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("WebDAV URL (예: http://192.168.0.10:5005/music)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("아이디 (선택)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("비밀번호 (선택)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddServer(name.trim().ifBlank { "WebDAV" }, url.trim(), username.trim(), password)
                        showAddServerDialog = false
                    },
                    enabled = url.startsWith("http://") || url.startsWith("https://")
                ) { Text("저장") }
            },
            dismissButton = {
                TextButton(onClick = { showAddServerDialog = false }) { Text("취소") }
            }
        )
    }
}
