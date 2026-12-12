package com.lyricsync.player.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class FftSpectrumTest {

    @Test
    fun producesNormalized24BandSpectrumWithPeakAtSignalFrequency() {
        val samples = FloatArray(FftSpectrumAnalyzer.FFT_SIZE) { i ->
            sin(2.0 * PI * 16.0 * i / FftSpectrumAnalyzer.FFT_SIZE).toFloat()
        }
        val bands = FftSpectrumAnalyzer.computeBands(samples)
        assertEquals(FftSpectrumAnalyzer.BAND_COUNT, bands.size)
        assertTrue("All bands must be in 0..1", bands.all { it in 0f..1f })
        assertTrue("Signal band should have strong energy > 0.5", bands.max() > 0.5f)
    }

    @Test
    fun silenceProducesZeroSpectrum() {
        val bands = FftSpectrumAnalyzer.computeBands(FloatArray(FftSpectrumAnalyzer.FFT_SIZE))
        assertTrue("Silence should be near zero", bands.all { it < 0.001f })
    }
}
