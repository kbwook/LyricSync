package com.lyricsync.player.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 긴 텍스트를 평소에는 자동 스크롤하지 않고 정지 상태로 표시하다가,
 * - 손으로 터치 후 좌우 드래그하여 직접 스크롤하거나
 * - (enableHoldAutoScroll = true 시) 손가락으로 터치하고 누르고 있으면 부드럽게 왼쪽으로 스크롤해 전체 텍스트를 보여주는 컴포넌트.
 */
@Composable
fun HoldToScrollText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
    color: Color = Color.Unspecified,
    enableHoldAutoScroll: Boolean = false
) {
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    val holdModifier = if (enableHoldAutoScroll) {
        Modifier.pointerInput(text) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                var scrollJob: Job? = null
                if (scrollState.maxValue > 0) {
                    scrollJob = scope.launch {
                        delay(260L)
                        val remaining = (scrollState.maxValue - scrollState.value).coerceAtLeast(0)
                        if (remaining > 0) {
                            val durationMs = (remaining * 14).coerceIn(800, 12_000)
                            scrollState.animateScrollTo(
                                value = scrollState.maxValue,
                                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
                            )
                        }
                    }
                }
                waitForUpOrCancellation()
                scrollJob?.cancel()
                if (scrollState.value > 0) {
                    scope.launch {
                        scrollState.animateScrollTo(0, animationSpec = tween(350))
                    }
                }
            }
        }
    } else {
        Modifier
    }

    Text(
        text = text,
        style = style,
        fontWeight = fontWeight,
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .then(holdModifier)
            .horizontalScroll(scrollState)
    )
}
