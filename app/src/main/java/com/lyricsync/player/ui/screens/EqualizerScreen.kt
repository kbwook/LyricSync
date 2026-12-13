package com.lyricsync.player.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BluetoothAudio
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lyricsync.player.audio.DspAudioProcessor
import com.lyricsync.player.data.model.AudioOutputDevice
import com.lyricsync.player.data.model.AudioOutputType
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.data.model.PlaybackTransitionSettings
import com.lyricsync.player.data.model.ReverbPreset
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    settings: DspSettings,
    outputDevice: AudioOutputDevice,
    autoSwitchProfile: Boolean,
    transitionSettings: PlaybackTransitionSettings,
    onUpdateSettings: ((DspSettings) -> DspSettings) -> Unit,
    onApplyPreset: (String) -> Unit,
    onToggleAutoSwitchProfile: (Boolean) -> Unit,
    onUpdateTransitionSettings: ((PlaybackTransitionSettings) -> PlaybackTransitionSettings) -> Unit,
    onBack: () -> Unit
) {
    val freqs = if (settings.is20Band) {
        DspAudioProcessor.FREQUENCIES_20_BAND
    } else {
        DspAudioProcessor.FREQUENCIES_10_BAND
    }

    val deviceIcon = when (outputDevice.deviceType) {
        AudioOutputType.BLUETOOTH -> Icons.Default.BluetoothAudio
        AudioOutputType.USB_AUDIO -> Icons.Default.Usb
        AudioOutputType.WIRED_HEADPHONE -> Icons.Default.Headphones
        AudioOutputType.SPEAKER -> Icons.Default.Speaker
    }

    // 배타적 음량 평준화 모드: 0=끄기, 1=ReplayGain, 2=자동 평준화(RG+AGC)
    val volumeNormMode = when {
        settings.agcEnabled -> 2
        settings.replayGainEnabled -> 1
        else -> 0
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("이퀄라이저 & 음장 프로파일") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "뒤로")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        onUpdateSettings {
                            DspSettings(
                                enabled = false,
                                eqEnabled = true,
                                is20Band = it.is20Band,
                                bandGainsDb = List(freqs.size) { 0f },
                                replayGainEnabled = it.replayGainEnabled,
                                agcEnabled = it.agcEnabled,
                                currentTrackReplayGainDb = it.currentTrackReplayGainDb,
                                presetName = "Flat"
                            )
                        }
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "모든 EQ/음장 초기화")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. 출력 장치 프로파일 (단일 통합 옵션)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(deviceIcon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("현재 연결된 출력 장치", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            Text(outputDevice.displayName, fontWeight = FontWeight.Bold)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("출력 장치 변경 시 설정된 프로파일로 자동 전환", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "스피커, 유선 이어폰, 블루투스 기기별로 설정을 자동 저장·적용합니다.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(checked = autoSwitchProfile, onCheckedChange = onToggleAutoSwitchProfile)
                    }
                }
            }

            // 2. EQ 프리셋 & 그래픽 이퀄라이저 (사용 시 DSP 자동 ON, Flat 시 자동 OFF)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("EQ 프리셋 & 이퀄라이저", fontWeight = FontWeight.Bold)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("20밴드", style = MaterialTheme.typography.labelMedium)
                            Switch(
                                checked = settings.is20Band,
                                onCheckedChange = { is20 ->
                                    onUpdateSettings { cur ->
                                        val targetSize = if (is20) 20 else 10
                                        cur.copy(
                                            is20Band = is20,
                                            bandGainsDb = List(targetSize) { idx ->
                                                cur.bandGainsDb.getOrElse(if (is20) idx / 2 else idx * 2) { 0f }
                                            },
                                            presetName = if (cur.hasActiveEq) "Custom" else "Flat"
                                        )
                                    }
                                }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DspAudioProcessor.PRESETS_10_BAND.keys.forEach { preset ->
                            FilterChip(
                                selected = settings.presetName == preset,
                                onClick = { onApplyPreset(preset) },
                                label = { Text(preset) }
                            )
                        }
                    }

                    freqs.forEachIndexed { idx, hz ->
                        val gain = settings.bandGainsDb.getOrElse(idx) { 0f }
                        val label = if (hz >= 1000f) {
                            val khz = hz / 1000f
                            if (khz % 1f == 0f) "${khz.toInt()}kHz" else "%.1fkHz".format(khz)
                        } else {
                            "${hz.toInt()}Hz"
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.22f))
                            Slider(
                                value = gain,
                                onValueChange = { newGain ->
                                    onUpdateSettings { cur ->
                                        val list = MutableList(freqs.size) { i -> cur.bandGainsDb.getOrElse(i) { 0f } }
                                        list[idx] = newGain
                                        cur.copy(
                                            eqEnabled = true,
                                            bandGainsDb = list,
                                            presetName = "Custom"
                                        )
                                    }
                                },
                                valueRange = -12f..12f,
                                modifier = Modifier.weight(0.60f)
                            )
                            Text("%+.1fdB".format(gain), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.18f))
                        }
                    }
                }
            }

            // 3. LyricSync 음장효과 (독립 공간·음색 효과, 사용 시 DSP 자동 ON)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("LyricSync 음장효과", fontWeight = FontWeight.Bold)

                    EffectSliderRow(
                        label = "X-Bass (저음 강화)",
                        value = settings.xBassLevel,
                        onValueChange = { v -> onUpdateSettings { it.copy(xBassLevel = v) } }
                    )

                    EffectSliderRow(
                        label = "X-Wide (스테레오 확장)",
                        value = settings.xWideLevel,
                        onValueChange = { v -> onUpdateSettings { it.copy(xWideLevel = v) } }
                    )

                    EffectSliderRow(
                        label = "Crystalizer (고역 선명도)",
                        value = settings.crystalizerLevel,
                        onValueChange = { v -> onUpdateSettings { it.copy(crystalizerLevel = v) } }
                    )

                    Text("Reverb (공간 잔향)", style = MaterialTheme.typography.labelMedium)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReverbPreset.entries.forEach { preset ->
                            FilterChip(
                                selected = settings.reverbPreset == preset,
                                onClick = {
                                    onUpdateSettings {
                                        it.copy(
                                            reverbPreset = preset,
                                            reverbLevel = when {
                                                preset == ReverbPreset.OFF -> 0f
                                                it.reverbLevel < 0.1f -> 0.45f
                                                else -> it.reverbLevel
                                            }
                                        )
                                    }
                                },
                                label = { Text(preset.label) }
                            )
                        }
                    }

                    if (settings.reverbPreset != ReverbPreset.OFF) {
                        EffectSliderRow(
                            label = "Reverb 잔향 강도",
                            value = settings.reverbLevel,
                            onValueChange = { v -> onUpdateSettings { it.copy(reverbLevel = v) } }
                        )
                    }
                }
            }

            // 4. 음량 평준화 (배타적 3단 선택) & 트랙 전환
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("음량 평준화 & 트랙 전환", fontWeight = FontWeight.Bold)

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("음량 평준화 모드", style = MaterialTheme.typography.bodyMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = volumeNormMode == 0,
                                onClick = { onUpdateSettings { it.copy(replayGainEnabled = false, agcEnabled = false) } },
                                label = { Text("끄기") }
                            )
                            FilterChip(
                                selected = volumeNormMode == 1,
                                onClick = { onUpdateSettings { it.copy(replayGainEnabled = true, agcEnabled = false) } },
                                label = { Text("ReplayGain") }
                            )
                            FilterChip(
                                selected = volumeNormMode == 2,
                                onClick = { onUpdateSettings { it.copy(replayGainEnabled = true, agcEnabled = true) } },
                                label = { Text("자동 평준화 (RG+AGC)") }
                            )
                        }
                        if (volumeNormMode >= 1 && settings.currentTrackReplayGainDb != null) {
                            Text(
                                text = "현재 트랙 ReplayGain: %+.1f dB".format(settings.currentTrackReplayGainDb),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("일시정지/재개 시 페이드 인·아웃", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = transitionSettings.fadeInOutEnabled,
                            onCheckedChange = { v -> onUpdateTransitionSettings { it.copy(fadeInOutEnabled = v) } }
                        )
                    }

                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("트랙 전환 크로스페이드", style = MaterialTheme.typography.bodyMedium)
                            Text(
                                if (transitionSettings.crossfadeSeconds == 0) "Gapless (끊김 없음)"
                                else "${transitionSettings.crossfadeSeconds}초",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = transitionSettings.crossfadeSeconds.toFloat(),
                            onValueChange = { v ->
                                onUpdateTransitionSettings { it.copy(crossfadeSeconds = v.roundToInt()) }
                            },
                            valueRange = 0f..8f,
                            steps = 7
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun EffectSliderRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("${(value * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1f
        )
    }
}
