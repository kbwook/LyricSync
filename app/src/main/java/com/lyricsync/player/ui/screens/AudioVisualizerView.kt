package com.lyricsync.player.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.lyricsync.player.audio.DspEngineHolder
import com.lyricsync.player.audio.FftSpectrumAnalyzer
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

enum class VisualizerStyle(val label: String) {
    CLASSIC_LED("클래식 LED"),
    CIRCULAR_PULSE("원형 펄스"),
    NEON_WAVE("네온 웨이브"),
    SYMMETRIC_BAR("대칭 사운드바"),
    MIRROR_BARS("미러 스펙트럼")
}

/**
 * 음악 주파수(24밴드 PCM FFT)에 실시간 반응하는 5가지 동적 이퀄라이저 시각화 뷰.
 * 화면을 탭하면 다음 스타일로 자연스럽게 전환됩니다.
 */
@Composable
fun AudioVisualizerView(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    showStyleHint: Boolean = true
) {
    DisposableEffect(Unit) {
        DspEngineHolder.setVisualizerEnabled(true)
        onDispose {
            DspEngineHolder.setVisualizerEnabled(false)
        }
    }

    val rawBands by DspEngineHolder.spectrumFlow.collectAsState()
    var styleIndex by remember { mutableIntStateOf(0) }
    val currentStyle = VisualizerStyle.entries[styleIndex % VisualizerStyle.entries.size]

    // 부드러운 어택/디케이 스무딩 + 피크 홀드 캡 상태
    val smoothed = remember { FloatArray(FftSpectrumAnalyzer.BAND_COUNT) { 0.05f } }
    val peaks = remember { FloatArray(FftSpectrumAnalyzer.BAND_COUNT) { 0.05f } }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isPlaying) {
        while (true) {
            val src = rawBands
            for (i in smoothed.indices) {
                val target = if (isPlaying && i < src.size) src[i].coerceIn(0.03f, 1f) else 0.03f
                // 빠른 상승(Attack), 부드러운 하강(Decay)
                smoothed[i] = if (target > smoothed[i]) {
                    smoothed[i] + (target - smoothed[i]) * 0.55f
                } else {
                    smoothed[i] + (target - smoothed[i]) * 0.16f
                }
                // 피크 홀드 낙하
                if (smoothed[i] >= peaks[i]) {
                    peaks[i] = smoothed[i]
                } else {
                    peaks[i] = (peaks[i] - 0.014f).coerceAtLeast(smoothed[i])
                }
            }
            frameTick++
            delay(24L) // ~40fps silky smooth
        }
    }

    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val tertiaryColor = MaterialTheme.colorScheme.tertiary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(220.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                styleIndex = (styleIndex + 1) % VisualizerStyle.entries.size
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // frameTick을 읽어 프레임마다 자연스럽게 리드로우
            val phase = (frameTick % 3600L) * 0.03f
            when (currentStyle) {
                VisualizerStyle.CLASSIC_LED -> drawClassicLed(smoothed, peaks, primaryColor, secondaryColor, tertiaryColor)
                VisualizerStyle.CIRCULAR_PULSE -> drawCircularPulse(smoothed, phase, primaryColor, secondaryColor, tertiaryColor)
                VisualizerStyle.NEON_WAVE -> drawNeonWave(smoothed, primaryColor, secondaryColor, tertiaryColor)
                VisualizerStyle.SYMMETRIC_BAR -> drawSymmetricBars(smoothed, primaryColor, secondaryColor)
                VisualizerStyle.MIRROR_BARS -> drawMirrorBars(smoothed, primaryColor, secondaryColor)
            }
        }

        if (showStyleHint) {
            Text(
                text = "${currentStyle.label} · 탭하여 스타일 변경",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 2.dp)
            )
        }
    }
}

/** 1. 클래식 하이파이 세그먼트 LED + 피크 홀드 이퀄라이저 */
private fun DrawScope.drawClassicLed(
    bands: FloatArray,
    peaks: FloatArray,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val count = bands.size
    val gapX = 5.dp.toPx()
    val barW = ((size.width - gapX * (count - 1)) / count).coerceAtLeast(4f)
    val usableH = size.height * 0.86f
    val bottomY = size.height * 0.88f
    val segments = 14
    val segGap = 3.dp.toPx()
    val segH = ((usableH - segGap * (segments - 1)) / segments).coerceAtLeast(3f)

    for (i in 0 until count) {
        val x = i * (barW + gapX)
        val activeSegs = (bands[i] * segments).toInt().coerceIn(1, segments)
        val peakSeg = (peaks[i] * segments).toInt().coerceIn(0, segments - 1)

        for (s in 0 until segments) {
            val y = bottomY - (s + 1) * segH - s * segGap
            val ratio = s.toFloat() / segments.toFloat()
            val segColor = when {
                ratio > 0.78f -> tertiary
                ratio > 0.45f -> secondary
                else -> primary
            }
            val alpha = when {
                s < activeSegs -> 0.95f
                s == peakSeg && peaks[i] > 0.08f -> 0.9f
                else -> 0.10f
            }
            drawRoundRect(
                color = segColor.copy(alpha = alpha),
                topLeft = Offset(x, y),
                size = Size(barW, segH),
                cornerRadius = CornerRadius(3f, 3f)
            )
        }
    }
}

/** 2. 360도 원형 펄스 링 스펙트럼 */
private fun DrawScope.drawCircularPulse(
    bands: FloatArray,
    phase: Float,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val cx = size.width / 2f
    val cy = size.height * 0.46f
    val maxR = min(size.width, size.height) * 0.42f
    val bass = (bands[0] + bands[1] + bands[2]) / 3f
    val baseR = maxR * (0.42f + bass * 0.12f)

    // 중앙 저음 반응 글로우 링
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(primary.copy(alpha = 0.28f), Color.Transparent),
            center = Offset(cx, cy),
            radius = baseR * 1.35f
        ),
        radius = baseR * 1.35f,
        center = Offset(cx, cy)
    )
    drawCircle(
        color = primary.copy(alpha = 0.65f),
        radius = baseR,
        center = Offset(cx, cy),
        style = Stroke(width = 2.5.dp.toPx())
    )

    val totalSpokes = bands.size * 2
    for (i in 0 until totalSpokes) {
        val bandVal = bands[i % bands.size]
        val angle = (2.0 * PI * i / totalSpokes) + phase * 0.25
        val spokeLen = bandVal * (maxR - baseR) * 1.15f + 6f
        val startX = cx + (baseR + 4f) * cos(angle).toFloat()
        val startY = cy + (baseR + 4f) * sin(angle).toFloat()
        val endX = cx + (baseR + 4f + spokeLen) * cos(angle).toFloat()
        val endY = cy + (baseR + 4f + spokeLen) * sin(angle).toFloat()

        val color = if (i % 3 == 0) tertiary else if (i % 2 == 0) secondary else primary
        drawLine(
            color = color.copy(alpha = 0.9f),
            start = Offset(startX, startY),
            end = Offset(endX, endY),
            strokeWidth = 3.2.dp.toPx(),
            cap = StrokeCap.Round
        )
    }
}

/** 3. 듀얼 레이어 유체 네온 웨이브 곡선 */
private fun DrawScope.drawNeonWave(
    bands: FloatArray,
    primary: Color,
    secondary: Color,
    tertiary: Color
) {
    val count = bands.size
    val baseY = size.height * 0.84f
    val maxH = size.height * 0.72f
    val stepX = size.width / (count - 1).coerceAtLeast(1)

    fun buildWavePath(scale: Float, shift: Int): Path {
        val p = Path()
        p.moveTo(0f, baseY)
        var prevX = 0f
        var prevY = baseY - bands[shift % count] * maxH * scale
        p.lineTo(prevX, prevY)
        for (i in 1 until count) {
            val x = i * stepX
            val y = baseY - bands[(i + shift) % count] * maxH * scale
            val midX = (prevX + x) / 2f
            p.cubicTo(midX, prevY, midX, y, x, y)
            prevX = x
            prevY = y
        }
        return p
    }

    val backWave = buildWavePath(scale = 0.72f, shift = 3)
    val backFill = Path().apply {
        addPath(backWave)
        lineTo(size.width, baseY)
        lineTo(0f, baseY)
        close()
    }
    drawPath(
        path = backFill,
        brush = Brush.verticalGradient(
            colors = listOf(secondary.copy(alpha = 0.35f), Color.Transparent),
            startY = baseY - maxH,
            endY = baseY
        )
    )
    drawPath(backWave, color = secondary.copy(alpha = 0.75f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))

    val frontWave = buildWavePath(scale = 1.0f, shift = 0)
    val frontFill = Path().apply {
        addPath(frontWave)
        lineTo(size.width, baseY)
        lineTo(0f, baseY)
        close()
    }
    drawPath(
        path = frontFill,
        brush = Brush.verticalGradient(
            colors = listOf(primary.copy(alpha = 0.45f), Color.Transparent),
            startY = baseY - maxH,
            endY = baseY
        )
    )
    drawPath(
        path = frontWave,
        brush = Brush.horizontalGradient(listOf(primary, secondary, tertiary)),
        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
    )
}

/** 4. 중앙 대칭 사운드바 이퀄라이저 */
private fun DrawScope.drawSymmetricBars(
    bands: FloatArray,
    primary: Color,
    secondary: Color
) {
    val count = bands.size
    val gap = 6.dp.toPx()
    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
    val centerY = size.height * 0.46f
    val maxHalf = size.height * 0.38f

    val brush = Brush.verticalGradient(
        colors = listOf(secondary, primary, secondary),
        startY = centerY - maxHalf,
        endY = centerY + maxHalf
    )

    for (i in 0 until count) {
        val halfH = (bands[i] * maxHalf).coerceAtLeast(4f)
        val x = i * (barW + gap)
        drawRoundRect(
            brush = brush,
            topLeft = Offset(x, centerY - halfH),
            size = Size(barW, halfH * 2f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}

/** 5. 미러 반사 스펙트럼 바 */
private fun DrawScope.drawMirrorBars(
    bands: FloatArray,
    primary: Color,
    secondary: Color
) {
    val count = bands.size
    val gap = 6.dp.toPx()
    val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(4f)
    val midY = size.height * 0.64f
    val maxH = size.height * 0.56f

    val topBrush = Brush.verticalGradient(
        colors = listOf(secondary, primary),
        startY = midY - maxH,
        endY = midY
    )

    for (i in 0 until count) {
        val h = (bands[i] * maxH).coerceAtLeast(4f)
        val x = i * (barW + gap)
        drawRoundRect(
            brush = topBrush,
            topLeft = Offset(x, midY - h),
            size = Size(barW, h),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
        drawRoundRect(
            color = primary.copy(alpha = 0.25f),
            topLeft = Offset(x, midY + 4f),
            size = Size(barW, h * 0.35f),
            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
        )
    }
}
