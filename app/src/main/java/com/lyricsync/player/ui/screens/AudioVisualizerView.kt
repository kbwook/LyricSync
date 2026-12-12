package com.lyricsync.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.lyricsync.player.audio.DspEngineHolder

/**
 * 실시간 24밴드 PCM FFT 오디오 시각화 (스펙트럼 바 + 미러 반사).
 */
@Composable
fun AudioVisualizerView(
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    DisposableEffect(Unit) {
        DspEngineHolder.setVisualizerEnabled(true)
        onDispose {
            DspEngineHolder.setVisualizerEnabled(false)
        }
    }

    val bands by DspEngineHolder.spectrumFlow.collectAsState()
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(140.dp)
    ) {
        val count = bands.size.coerceAtLeast(1)
        val gap = 6.dp.toPx()
        val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
        val midY = size.height * 0.68f
        val maxBarHeight = size.height * 0.62f

        val topBrush = Brush.verticalGradient(
            colors = listOf(secondaryColor, primaryColor),
            startY = midY - maxBarHeight,
            endY = midY
        )

        for (i in 0 until count) {
            val mag = if (isPlaying) bands[i].coerceIn(0.04f, 1f) else 0.04f
            val h = mag * maxBarHeight
            val x = i * (barWidth + gap)

            // 메인 스펙트럼 바
            drawRoundRect(
                brush = topBrush,
                topLeft = Offset(x, midY - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )

            // 하단 미러 반사 바
            val mirrorH = h * 0.35f
            drawRoundRect(
                color = primaryColor.copy(alpha = 0.28f),
                topLeft = Offset(x, midY + 4f),
                size = Size(barWidth, mirrorH),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
            )
        }
    }
}
