package com.lyricsync.player.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.lyricsync.player.BuildConfig
import com.lyricsync.player.data.SettingsBackupManager
import com.lyricsync.player.data.model.AudioTrack
import com.lyricsync.player.data.model.PlayerDisplayMode
import com.lyricsync.player.data.model.UserPlaylist
import com.lyricsync.player.data.remote.AppUpdateChecker
import com.lyricsync.player.data.remote.AppUpdateInfo
import com.lyricsync.player.ui.theme.AppThemeMode

/**
 * 앱 환경 설정 다이얼로그 (컬러 테마, 팝업 없는 자동 태그 쓰기 권한, 가사 자동 태그 임베딩, 폴더 보기 방식, 음성녹음 자동 제외).
 */
@Composable
fun AppSettingsDialog(
    currentTheme: AppThemeMode,
    currentDisplayMode: PlayerDisplayMode,
    hasAllFilesAccess: Boolean,
    autoEmbedLyrics: Boolean,
    autoFetchMetadataAndArt: Boolean,
    keepScreenOnWhilePlaying: Boolean,
    hideSystemNavBar: Boolean,
    androidAutoLyricsEnabled: Boolean,
    flatFolderView: Boolean,
    autoExcludeRecordings: Boolean,
    hasExternalSettingsFile: Boolean,
    isCheckingUpdate: Boolean,
    availableUpdate: AppUpdateInfo?,
    updateStatusText: String?,
    isDownloadingUpdate: Boolean,
    updateDownloadProgress: Int,
    geminiApiKeyMasked: String,
    isUsingCustomGeminiKey: Boolean,
    hasDefaultGeminiKey: Boolean,
    isTestingGeminiKey: Boolean,
    geminiTestStatus: String?,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectDisplayMode: (PlayerDisplayMode) -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onToggleAutoEmbedLyrics: (Boolean) -> Unit,
    onToggleAutoFetchMetadataAndArt: (Boolean) -> Unit,
    onToggleKeepScreenOn: (Boolean) -> Unit,
    onToggleHideSystemNavBar: (Boolean) -> Unit,
    onToggleAndroidAutoLyrics: (Boolean) -> Unit,
    onToggleFlatFolderView: (Boolean) -> Unit,
    onToggleAutoExcludeRecordings: (Boolean) -> Unit,
    onCheckForUpdate: () -> Unit,
    onDownloadAndInstallUpdate: () -> Unit,
    onSaveGeminiApiKey: (String) -> Unit,
    onResetGeminiApiKeyToDefault: () -> Unit,
    onTestGeminiApiKey: (String?) -> Unit,
    onExportSettings: () -> Unit,
    onImportSettings: () -> Unit,
    onUninstallApp: (deleteSettingsFile: Boolean) -> Unit,
    onOpenUrl: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var geminiKeyInput by remember { mutableStateOf("") }
    var showUninstallDialog by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("환경 설정") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. 상용 앱 스타일 스킨 테마 선택기 (2열 비주얼 프리뷰 카드)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("플레이어 스킨 테마", fontWeight = FontWeight.SemiBold)
                    AppThemeMode.entries.chunked(2).forEach { rowModes ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowModes.forEach { mode ->
                                val isSelected = currentTheme == mode
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = mode.bgPreview),
                                    border = androidx.compose.foundation.BorderStroke(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) mode.accentPreview else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                                    ),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { onSelectTheme(mode) }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(12.dp)
                                                    .clip(CircleShape)
                                                    .background(mode.accentPreview)
                                            )
                                            Text(
                                                text = mode.displayName,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (mode.isDark) androidx.compose.ui.graphics.Color(0xFFF5F5F7)
                                                else androidx.compose.ui.graphics.Color(0xFF1F1A17),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = mode.subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (mode.isDark) androidx.compose.ui.graphics.Color(0xFFA8A8B3)
                                            else androidx.compose.ui.graphics.Color(0xFF6B5A49),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 2. 플레이어 화면 표시 모드 (4종)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("플레이어 화면 표시 모드", fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PlayerDisplayMode.entries.forEach { mode ->
                            FilterChip(
                                selected = currentDisplayMode == mode,
                                onClick = { onSelectDisplayMode(mode) },
                                label = { Text(mode.displayName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                    Text(
                        text = currentDisplayMode.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                // 3. 팝업 없는 자동 태그/가사 쓰기 권한 (Android 11+ MANAGE_EXTERNAL_STORAGE)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("팝업 없이 태그·가사 자동 저장", fontWeight = FontWeight.Medium)
                        Text(
                            text = if (hasAllFilesAccess) {
                                "허용됨 · 확인 팝업 없이 오디오 태그에 자동 기록됩니다."
                            } else {
                                "미허용 · '모든 파일 접근 권한'을 1회 허용하면 매번 뜨는 확인 팝업이 사라집니다."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasAllFilesAccess) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!hasAllFilesAccess) {
                        OutlinedButton(onClick = onRequestAllFilesAccess) {
                            Text("권한 허용")
                        }
                    }
                }

                HorizontalDivider()

                // 4. 누락된 태그 & 앨범 자켓 자동 수집
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("태그·앨범 이미지 자동 채우기", fontWeight = FontWeight.Medium)
                        Text(
                            "곡 재생 시 누락된 곡 정보와 앨범 자켓 이미지를 자동으로 찾아 오디오 태그에 저장합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoFetchMetadataAndArt,
                        onCheckedChange = onToggleAutoFetchMetadataAndArt
                    )
                }

                HorizontalDivider()

                // 5. 음악 재생 중 화면 계속 켜기 (끄면 시스템 화면 꺼짐 설정 따름)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("재생 중 화면 계속 켜기", fontWeight = FontWeight.Medium)
                        Text(
                            "켜면 음악이 재생되는 동안 화면이 꺼지지 않으며, 끄면 시스템 화면 꺼짐 설정대로 동작합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = keepScreenOnWhilePlaying,
                        onCheckedChange = onToggleKeepScreenOn
                    )
                }

                HorizontalDivider()

                // 5-2. 앱 실행 시 하단 시스템 메뉴바 숨기기 (몰입 모드)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("하단 시스템 메뉴바 숨기기", fontWeight = FontWeight.Medium)
                        Text(
                            "앱 실행 중 하단 내비게이션 바를 숨겨 넓은 화면으로 사용합니다. (하단에서 위로 스와이프하면 일시 표시)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = hideSystemNavBar,
                        onCheckedChange = onToggleHideSystemNavBar
                    )
                }

                HorizontalDivider()

                // 6. Android Auto 차량 화면 실시간 한 줄 가사 표시
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Android Auto 한 줄 가사 표시", fontWeight = FontWeight.Medium)
                        Text(
                            "차량 연결 시 싱크 가사의 현재 소절을 미디어 정보 영역에 실시간 표시합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = androidAutoLyricsEnabled,
                        onCheckedChange = onToggleAndroidAutoLyrics
                    )
                }

                HorizontalDivider()

                // 7. 폴더 보기 방식
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("전체 폴더 풀어서 보기", fontWeight = FontWeight.Medium)
                        Text(
                            "끄면 계층형(트리) 폴더 구조로 탐색하고, 켜면 모든 음원 폴더를 한 목록으로 표시합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = flatFolderView, onCheckedChange = onToggleFlatFolderView)
                }

                HorizontalDivider()

                // 5. 음성녹음 자동 제외
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("음성녹음/통화녹음 폴더 자동 제외", fontWeight = FontWeight.Medium)
                        Text(
                            "Recordings, Call, 음성녹음 폴더를 라이브러리에서 숨깁니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoExcludeRecordings, onCheckedChange = onToggleAutoExcludeRecordings)
                }

                HorizontalDivider()

                // 9. Gemini AI 파일명/폴더명 스마트 분류 API 키 설정
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Gemini AI 스마트 분류", fontWeight = FontWeight.Bold)
                            val badgeText = when {
                                isUsingCustomGeminiKey -> "사용자 키 ($geminiApiKeyMasked)"
                                hasDefaultGeminiKey -> "기본 키 ($geminiApiKeyMasked)"
                                else -> "미설정"
                            }
                            Text(
                                text = badgeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (geminiApiKeyMasked.isNotBlank()) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "파일명과 폴더명에서 노래 제목·가수·그룹·앨범을 Gemini AI로 정확히 분류해 태그와 가사를 검색합니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = geminiKeyInput,
                            onValueChange = { geminiKeyInput = it },
                            label = { Text("다른 Gemini API 키로 변경 (선택)") },
                            placeholder = { Text("AIza...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (!geminiTestStatus.isNullOrBlank()) {
                            Text(
                                text = geminiTestStatus,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Button(
                                onClick = {
                                    onSaveGeminiApiKey(geminiKeyInput)
                                    geminiKeyInput = ""
                                },
                                enabled = geminiKeyInput.isNotBlank(),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("키 저장")
                            }
                            OutlinedButton(
                                onClick = { onTestGeminiApiKey(geminiKeyInput.takeIf { it.isNotBlank() }) },
                                enabled = !isTestingGeminiKey && (geminiKeyInput.isNotBlank() || geminiApiKeyMasked.isNotBlank()),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (isTestingGeminiKey) "확인 중..." else "연결 테스트")
                            }
                        }
                        if (isUsingCustomGeminiKey && hasDefaultGeminiKey) {
                            TextButton(
                                onClick = {
                                    geminiKeyInput = ""
                                    onResetGeminiApiKeyToDefault()
                                }
                            ) {
                                Text("앱 기본 API 키로 복원")
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 9-2. 설정 파일 자동 백업 / 복원 & 앱 삭제
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("설정 파일 백업 · 복원", fontWeight = FontWeight.Bold)
                            Text(
                                text = if (hasExternalSettingsFile) "자동 저장됨" else "미생성",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (hasExternalSettingsFile) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        Text(
                            text = "변경된 설정은 ${SettingsBackupManager.DISPLAY_PATH}에 자동 저장되어 업데이트·재설치 시 이전 설정을 자동으로 불러옵니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = onExportSettings,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("내보내기")
                            }
                            OutlinedButton(
                                onClick = onImportSettings,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("불러오기")
                            }
                        }
                        TextButton(
                            onClick = { showUninstallDialog = true },
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Text("앱 삭제 (설정 보관 여부 선택)", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                HorizontalDivider()

                // 10. 앱 정보 (버전 · 제작자) 및 GitHub 업데이트 확인
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("LyricSync", fontWeight = FontWeight.Bold)
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "제작자: ${AppUpdateChecker.CREATOR_NAME} (${AppUpdateChecker.CREATOR_EMAIL})",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "GitHub: github.com/${AppUpdateChecker.GITHUB_OWNER}/${AppUpdateChecker.GITHUB_REPO}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { onOpenUrl(AppUpdateChecker.REPO_URL) }
                        )

                        if (!updateStatusText.isNullOrBlank()) {
                            Text(
                                text = updateStatusText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (availableUpdate != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }

                        if (isDownloadingUpdate) {
                            LinearProgressIndicator(
                                progress = { (updateDownloadProgress / 100f).coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "다운로드 진행률: $updateDownloadProgress%",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (availableUpdate != null && availableUpdate.releaseNotes.isNotBlank()) {
                            Text(
                                text = availableUpdate.releaseNotes.take(220),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (availableUpdate != null && !availableUpdate.apkDownloadUrl.isNullOrBlank()) {
                                Button(
                                    onClick = onDownloadAndInstallUpdate,
                                    enabled = !isDownloadingUpdate,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text("v${availableUpdate.latestVersion} 업데이트")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onCheckForUpdate,
                                    enabled = !isCheckingUpdate && !isDownloadingUpdate,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    if (isCheckingUpdate) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        Text("업데이트 확인")
                                    }
                                }
                            }
                            TextButton(
                                onClick = {
                                    onOpenUrl(availableUpdate?.htmlUrl ?: AppUpdateChecker.RELEASES_PAGE_URL)
                                }
                            ) {
                                Text("GitHub 릴리즈")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )

    if (showUninstallDialog) {
        AlertDialog(
            onDismissRequest = { showUninstallDialog = false },
            title = { Text("LyricSync 앱 삭제") },
            text = {
                Text(
                    "앱을 삭제할 때 외부 설정 파일(${SettingsBackupManager.DISPLAY_PATH})을 계속 보관할까요?\n" +
                        "보관하면 나중에 앱을 다시 설치할 때 이전 설정이 자동으로 복원됩니다."
                )
            },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(
                        onClick = {
                            showUninstallDialog = false
                            onUninstallApp(false)
                        }
                    ) {
                        Text("설정 유지하고 삭제")
                    }
                    TextButton(
                        onClick = {
                            showUninstallDialog = false
                            onUninstallApp(true)
                        }
                    ) {
                        Text("설정 파일까지 모두 삭제", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showUninstallDialog = false }) { Text("취소") }
            }
        )
    }
}

/**
 * 특수 기능 메뉴: 태그 누락 곡 관리 & 일괄 스마트 태그·가사 임베딩 다이얼로그.
 */
@Composable
fun TagManagementDialog(
    tracks: List<AudioTrack>,
    onAutoTagTrack: (AudioTrack) -> Unit,
    onStartBatchAutoTag: () -> Unit,
    onDismiss: () -> Unit
) {
    val missingCount = remember(tracks) { tracks.count { it.hasMissingBasicTags } }
    var onlyMissing by remember { mutableStateOf(missingCount > 0) }
    var query by remember { mutableStateOf("") }
    val displayList = remember(tracks, onlyMissing, query) {
        val base = if (onlyMissing) tracks.filter { it.hasMissingBasicTags } else tracks
        val q = query.trim().lowercase()
        if (q.isEmpty()) base else base.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.album.lowercase().contains(q) ||
                it.displayName.lowercase().contains(q)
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
                    Text("태그 관리 & 스마트 자동 보완", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "기본 태그가 누락된 곡: ${missingCount}곡 (전체 ${tracks.size}곡)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(Modifier.height(10.dp))
                if (missingCount > 0) {
                    Button(
                        onClick = {
                            onDismiss()
                            onStartBatchAutoTag()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("태그 누락 ${missingCount}곡 일괄 태그 + 가사 임베딩")
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("태그 누락 곡만 표시", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = onlyMissing, onCheckedChange = { onlyMissing = it })
                }

                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("곡 제목, 가수, 파일명 검색...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(6.dp))
                if (displayList.isEmpty()) {
                    Text(
                        text = "태그가 누락된 곡이 없습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 20.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(displayList, key = { it.id }) { track ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismiss()
                                        onAutoTagTrack(track)
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(track.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            "${track.artist} · ${track.displayName}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = "보완", tint = MaterialTheme.colorScheme.tertiary)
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

/**
 * 제외된 폴더 및 음성녹음 자동 제외 관리 다이얼로그.
 */
@Composable
fun ExcludedFoldersDialog(
    excludedFolders: Set<String>,
    autoExcludeRecordings: Boolean,
    onToggleAutoExcludeRecordings: (Boolean) -> Unit,
    onRestoreFolder: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("폴더 필터 & 제외 관리") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("음성녹음/통화녹음 자동 제외", fontWeight = FontWeight.Medium)
                        Text(
                            "Recordings, Call, 음성녹음 폴더를 목록에서 숨깁니다.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = autoExcludeRecordings, onCheckedChange = onToggleAutoExcludeRecordings)
                }

                HorizontalDivider()

                Text("직접 제외한 폴더 (${excludedFolders.size})", style = MaterialTheme.typography.labelLarge)
                if (excludedFolders.isEmpty()) {
                    Text(
                        "제외된 폴더가 없습니다.\n폴더 탭에서 원하지 않는 폴더의 숨김 아이콘을 눌러 제외할 수 있습니다.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(excludedFolders.sorted()) { path ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = path,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { onRestoreFolder(path) }) {
                                    Icon(Icons.Default.Restore, contentDescription = "복원", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("닫기") }
        }
    )
}

/**
 * 선택한 여러 곡(또는 폴더 전체)을 새 재생목록으로 생성하거나 기존 재생목록에 추가하는 다이얼로그.
 */
@Composable
fun SaveTracksToPlaylistDialog(
    selectedCount: Int,
    playlists: List<UserPlaylist>,
    onCreateNewPlaylist: (String) -> Unit,
    onAddToExistingPlaylist: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${selectedCount}곡을 재생목록에 저장") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("새 재생목록으로 만들기", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        placeholder = { Text("새 재생목록 이름") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            onCreateNewPlaylist(newName)
                            onDismiss()
                        },
                        enabled = newName.isNotBlank()
                    ) {
                        Text("생성")
                    }
                }

                if (playlists.isNotEmpty()) {
                    HorizontalDivider()
                    Text("기존 재생목록에 추가", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 200.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(playlists, key = { it.id }) { pl ->
                            OutlinedButton(
                                onClick = {
                                    onAddToExistingPlaylist(pl.id)
                                    onDismiss()
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("${pl.name} (${pl.trackIds.size}곡)")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("취소") }
        }
    )
}

/**
 * 재생목록 편집 화면에서 원하는 곡을 여러 개 체크해 바로 추가하는 검색형 멀티 선택 다이얼로그.
 */
@Composable
fun AddTracksToPlaylistDialog(
    playlistName: String,
    allTracks: List<AudioTrack>,
    existingTrackIds: Set<Long>,
    onConfirmAdd: (List<Long>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val selectedIds = remember { mutableStateListOf<Long>() }

    val filtered = remember(allTracks, query) {
        val q = query.trim().lowercase()
        allTracks.filter { t ->
            q.isBlank() ||
                t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.folderName.lowercase().contains(q)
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
                Text("'$playlistName'에 곡 추가", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("곡, 가수, 폴더 검색...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    items(filtered, key = { it.id }) { track ->
                        val alreadyIn = track.id in existingTrackIds
                        val isChecked = alreadyIn || track.id in selectedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !alreadyIn) {
                                    if (track.id in selectedIds) selectedIds.remove(track.id)
                                    else selectedIds.add(track.id)
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                enabled = !alreadyIn,
                                onCheckedChange = { checked ->
                                    if (checked) selectedIds.add(track.id) else selectedIds.remove(track.id)
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(track.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(
                                    text = if (alreadyIn) "${track.artist} · 이미 추가됨" else "${track.artist} · ${track.folderName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) { Text("취소") }
                    Button(
                        onClick = {
                            onConfirmAdd(selectedIds.toList())
                            onDismiss()
                        },
                        enabled = selectedIds.isNotEmpty()
                    ) {
                        Text("${selectedIds.size}곡 추가")
                    }
                }
            }
        }
    }
}
