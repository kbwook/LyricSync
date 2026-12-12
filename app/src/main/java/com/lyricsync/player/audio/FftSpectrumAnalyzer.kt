package com.lyricsync.player.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * RECORD_AUDIO 권한 없이 ExoPlayer PCM 버퍼에서 직접 24밴드 실시간 스펙트럼을 계산하는
 * 경량 Radix-2 FFT 분석기.
 */
object FftSpectrumAnalyzer {

    const val FFT_SIZE = 256
    const val BAND_COUNT = 24

    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / (FFT_SIZE - 1)))).toFloat()
    }

    /**
     * 256개 모노 정규화 PCM 샘플(-1.0..1.0)을 받아 24개 주파수 밴드 크기(0.0..1.0)를 반환합니다.
     */
    fun computeBands(samples: FloatArray): FloatArray {
        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)
        val len = minOf(samples.size, FFT_SIZE)
        for (i in 0 until len) {
            real[i] = samples[i] * hannWindow[i]
        }

        fftRadix2(real, imag)

        val half = FFT_SIZE / 2
        val mags = FloatArray(half)
        for (k in 0 until half) {
            mags[k] = sqrt(real[k] * real[k] + imag[k] * imag[k]) / (FFT_SIZE / 2f)
        }

        val bands = FloatArray(BAND_COUNT)
        val binsPerBand = (half - 1).toFloat() / BAND_COUNT.toFloat()
        for (b in 0 until BAND_COUNT) {
            val start = (1 + (b * binsPerBand).toInt()).coerceIn(1, half - 1)
            val end = (1 + ((b + 1) * binsPerBand).toInt()).coerceIn(start + 1, half)
            var peak = 0f
            for (k in start until end) {
                if (mags[k] > peak) peak = mags[k]
            }
            // 로그 스케일 정규화로 작은 소리도 시각적으로 자연스럽게 표현
            val dbNorm = (ln(1f + peak * 28f) / ln(29f)).coerceIn(0f, 1f)
            bands[b] = dbNorm
        }
        return bands
    }

    private fun fftRadix2(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]; real[i] = real[j]; real[j] = tr
                val ti = imag[i]; imag[i] = imag[j]; imag[j] = ti
            }
        }

        var size = 2
        while (size <= n) {
            val halfSize = size / 2
            val angleStep = -2.0 * PI / size
            for (i in 0 until n step size) {
                for (k in 0 until halfSize) {
                    val angle = angleStep * k
                    val wr = cos(angle).toFloat()
                    val wi = sin(angle).toFloat()
                    val idx1 = i + k
                    val idx2 = idx1 + halfSize
                    val tr = wr * real[idx2] - wi * imag[idx2]
                    val ti = wr * imag[idx2] + wi * real[idx2]
                    real[idx2] = real[idx1] - tr
                    imag[idx2] = imag[idx1] - ti
                    real[idx1] += tr
                    imag[idx1] += ti
                }
            }
            size = size shl 1
        }
    }
}
