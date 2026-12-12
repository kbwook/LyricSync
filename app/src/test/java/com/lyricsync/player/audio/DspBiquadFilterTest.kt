package com.lyricsync.player.audio

import com.lyricsync.player.data.tag.AudioTagManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sin

class DspBiquadFilterTest {

    @Test
    fun peakingEqAndLowShelfProduceFiniteStableOutput() {
        val eq = DspAudioProcessor.BiquadFilter().apply {
            setPeakingEq(44100.0, 1000.0, 1.4, 9.0)
        }
        val bass = DspAudioProcessor.BiquadFilter().apply {
            setLowShelf(44100.0, 85.0, 0.707, 10.0)
        }

        var maxAbs = 0f
        for (i in 0 until 2000) {
            val sample = (sin(2.0 * Math.PI * 1000.0 * i / 44100.0) * 0.5).toFloat()
            val out = bass.process(eq.process(sample))
            assertTrue("Filter output must be finite", out.isFinite())
            if (abs(out) > maxAbs) maxAbs = abs(out)
        }
        assertTrue("Expected boosted signal > 0.9, got $maxAbs", maxAbs > 0.9f)
    }

    @Test
    fun crystalizerHighShelfBoostsHighFrequencies() {
        val crystal = DspAudioProcessor.BiquadFilter().apply {
            setHighShelf(44100.0, 6500.0, 0.707, 8.0)
        }
        var maxOut = 0f
        for (i in 0 until 1000) {
            val sample = (sin(2.0 * Math.PI * 10000.0 * i / 44100.0) * 0.3).toFloat()
            val out = crystal.process(sample)
            assertTrue(out.isFinite())
            if (abs(out) > maxOut) maxOut = abs(out)
        }
        assertTrue("Expected high-freq boost > 0.55, got $maxOut", maxOut > 0.55f)
    }

    @Test
    fun schroederReverbGeneratesFiniteDecayTail() {
        val reverb = DspAudioProcessor.SchroederReverb(44100).apply {
            configure(roomSize = 0.72f, damping = 0.4f)
        }
        // Impulse at t=0 followed by silence
        reverb.process(1.0f)
        var tailEnergy = 0f
        for (i in 1 until 4000) {
            val out = reverb.process(0f)
            assertTrue("Reverb sample must be finite", out.isFinite())
            tailEnergy += abs(out)
        }
        assertTrue("Reverb should produce non-zero decay tail", tailEnergy > 0.1f)
    }

    @Test
    fun autoGainControllerBoostsQuietAndAttenuatesLoudSignals() {
        val agcQuiet = DspAudioProcessor.AutoGainController()
        var gainQuiet = 1f
        for (i in 0 until 8000) {
            gainQuiet = agcQuiet.computeGain(0.05f)
        }
        assertTrue("AGC should boost quiet signal (> 1.2x), got $gainQuiet", gainQuiet > 1.2f)

        val agcLoud = DspAudioProcessor.AutoGainController()
        var gainLoud = 1f
        for (i in 0 until 8000) {
            gainLoud = agcLoud.computeGain(0.85f)
        }
        assertTrue("AGC should attenuate loud signal (< 0.8x), got $gainLoud", gainLoud < 0.8f)
    }

    @Test
    fun replayGainStringParsesStandardFormats() {
        assertEquals(-6.45f, AudioTagManager.parseReplayGainString("-6.45 dB")!!, 0.001f)
        assertEquals(2.10f, AudioTagManager.parseReplayGainString("+2.10 dB")!!, 0.001f)
        assertEquals(-4.2f, AudioTagManager.parseReplayGainString("REPLAYGAIN_TRACK_GAIN=-4.2 dB")!!, 0.001f)
        assertNull(AudioTagManager.parseReplayGainString(""))
    }
}
