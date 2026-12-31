package com.lyricsync.player.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.lyricsync.player.data.model.DspSettings
import com.lyricsync.player.data.model.ReverbPreset
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * jetAudio+ 스타일 실시간 오디오 음장(DSP) 프로세서 (Phase 2 고도화).
 * - 10밴드 / 20밴드 그래픽 이퀄라이저 (Biquad Peaking EQ 필터 뱅크)
 * - X-Bass (85Hz Low-Shelf 저음 부스트)
 * - Crystalizer (6.5kHz High-Shelf 고역 선명도 복원)
 * - X-Wide (Mid-Side 스테레오 음장 확장)
 * - Reverb (Schroeder 멀티-콤 + 올패스 공간 잔향)
 * - ReplayGain 태그 게인 & 실시간 RMS AGC (자동 이득 조절)
 * - 소프트 클리핑 리미터 (과부스트 시 왜곡 방지)
 */
@OptIn(UnstableApi::class)
class DspAudioProcessor : BaseAudioProcessor() {

    companion object {
        val FREQUENCIES_10_BAND = floatArrayOf(
            31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f
        )

        val FREQUENCIES_20_BAND = floatArrayOf(
            31f, 44f, 62f, 88f, 125f, 177f, 250f, 354f, 500f, 707f,
            1000f, 1414f, 2000f, 2828f, 4000f, 5657f, 8000f, 11314f, 16000f, 18000f
        )

        val PRESETS_10_BAND: Map<String, List<Float>> = linkedMapOf(
            "Flat" to listOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Pop" to listOf(-1f, 2f, 4f, 5f, 3f, 0f, -1f, 1f, 2f, 2f),
            "Rock" to listOf(5f, 4f, 2f, 0f, -1f, 1f, 3f, 4f, 5f, 5f),
            "Jazz" to listOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 1f, 3f, 4f),
            "Classical" to listOf(4f, 3f, 2f, 1f, 0f, 0f, 0f, 2f, 3f, 4f),
            "Vocal" to listOf(-2f, -1f, 0f, 2f, 4f, 5f, 4f, 2f, 0f, -1f),
            "Bass Boost" to listOf(7f, 6f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f),
            "Live" to listOf(-2f, 0f, 2f, 3f, 4f, 4f, 3f, 2f, 2f, 1f)
        )
    }

    @Volatile
    private var settings: DspSettings = DspSettings()

    @Volatile
    private var sampleRateHz: Int = 44100

    @Volatile
    private var channelCount: Int = 2

    @Volatile
    var visualizerEnabled: Boolean = false

    @Volatile
    var onSpectrumUpdated: ((FloatArray) -> Unit)? = null

    private val lock = Any()
    private val fftInputBuffer = FloatArray(FftSpectrumAnalyzer.FFT_SIZE)
    private var lastSpectrumEmitMs: Long = 0L
    private var eqFiltersL: Array<BiquadFilter> = emptyArray()
    private var eqFiltersR: Array<BiquadFilter> = emptyArray()
    private var bassFilterL = BiquadFilter()
    private var bassFilterR = BiquadFilter()
    private var crystalFilterL = BiquadFilter()
    private var crystalFilterR = BiquadFilter()
    private var reverbL = SchroederReverb(44100, stereoSpread = 0)
    private var reverbR = SchroederReverb(44100, stereoSpread = 23)
    private var agc = AutoGainController()

    fun updateSettings(newSettings: DspSettings) {
        settings = newSettings
        synchronized(lock) {
            rebuildFiltersLocked()
        }
    }

    fun currentSettings(): DspSettings = settings

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        val srChanged = sampleRateHz != inputAudioFormat.sampleRate
        sampleRateHz = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        synchronized(lock) {
            if (srChanged) {
                reverbL = SchroederReverb(sampleRateHz, stereoSpread = 0)
                reverbR = SchroederReverb(sampleRateHz, stereoSpread = 23)
            }
            rebuildFiltersLocked()
        }
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val current = settings

        val hasReplayGain = current.replayGainEnabled && current.currentTrackReplayGainDb != null
        val dspActive = current.hasActiveEffects
        val activeAny = dspActive || hasReplayGain || current.agcEnabled

        if (!activeAny || channelCount < 1) {
            if (visualizerEnabled) {
                emitSpectrumFromBuffer(inputBuffer)
            }
            out.put(inputBuffer)
            out.flip()
            return
        }

        val replayGainLinear = if (hasReplayGain) {
            10.0.pow((current.currentTrackReplayGainDb ?: 0f).toDouble() / 20.0).toFloat()
        } else 1f
        val useAgc = !hasReplayGain && current.agcEnabled

        val useEq = current.hasActiveEq
        val useBass = current.xBassLevel > 0.01f
        val useCrystal = current.crystalizerLevel > 0.01f
        val wideAmount = current.xWideLevel.coerceIn(0f, 1f)
        val useReverb = current.reverbPreset != ReverbPreset.OFF && current.reverbLevel > 0.01f
        val reverbWet = (current.reverbLevel.coerceIn(0f, 1f) * 0.45f)

        synchronized(lock) {
            if (channelCount == 2) {
                val frameCount = remaining / 4
                for (i in 0 until frameCount) {
                    var l = inputBuffer.short / 32768f
                    var r = inputBuffer.short / 32768f

                    // 1. ReplayGain 또는 AGC (음량 평준화)
                    if (hasReplayGain) {
                        l *= replayGainLinear
                        r *= replayGainLinear
                    } else if (useAgc) {
                        val agcGain = agc.computeGain((abs(l) + abs(r)) * 0.5f)
                        l *= agcGain
                        r *= agcGain
                    }

                    // 2. 10/20밴드 그래픽 EQ
                    if (useEq) {
                        for (b in eqFiltersL.indices) {
                            l = eqFiltersL[b].process(l)
                            r = eqFiltersR[b].process(r)
                        }
                    }

                    // 3. X-Bass (저음 강화)
                    if (useBass) {
                        l = bassFilterL.process(l)
                        r = bassFilterR.process(r)
                    }

                    // 4. Crystalizer (고역 선명도)
                    if (useCrystal) {
                        l = crystalFilterL.process(l)
                        r = crystalFilterR.process(r)
                    }

                    // 5. X-Wide (Mid-Side 스테레오 확장)
                    if (wideAmount > 0.01f) {
                        val mid = (l + r) * 0.5f
                        val side = (l - r) * 0.5f * (1f + wideAmount * 0.9f)
                        l = mid + side
                        r = mid - side
                    }

                    // 6. Reverb (공간 잔향)
                    if (useReverb) {
                        val wetL = reverbL.process(l)
                        val wetR = reverbR.process(r)
                        l = l * (1f - reverbWet * 0.35f) + wetL * reverbWet
                        r = r * (1f - reverbWet * 0.35f) + wetR * reverbWet
                    }

                    // 7. NaN/무한대 방어 + 소프트 클리핑 리미터
                    if (!l.isFinite()) l = 0f
                    if (!r.isFinite()) r = 0f
                    l = softLimit(l)
                    r = softLimit(r)

                    out.putShort((l * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                    out.putShort((r * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            } else {
                val sampleCount = remaining / 2
                for (i in 0 until sampleCount) {
                    var s = inputBuffer.short / 32768f
                    if (hasReplayGain) {
                        s *= replayGainLinear
                    } else if (useAgc) {
                        s *= agc.computeGain(abs(s))
                    }
                    if (useEq) {
                        for (b in eqFiltersL.indices) {
                            s = eqFiltersL[b].process(s)
                        }
                    }
                    if (useBass) s = bassFilterL.process(s)
                    if (useCrystal) s = crystalFilterL.process(s)
                    if (useReverb) {
                        val wet = reverbL.process(s)
                        s = s * (1f - reverbWet * 0.35f) + wet * reverbWet
                    }
                    s = softLimit(s)
                    out.putShort((s * 32767f).toInt().coerceIn(-32768, 32767).toShort())
                }
            }
        }
        out.flip()
        if (visualizerEnabled) {
            emitSpectrumFromBuffer(out)
        }
    }

    private fun emitSpectrumFromBuffer(buffer: ByteBuffer) {
        val now = System.currentTimeMillis()
        if (now - lastSpectrumEmitMs < 33L) return
        lastSpectrumEmitMs = now

        val startPos = buffer.position()
        val limit = buffer.limit()
        val bytesPerFrame = (channelCount.coerceAtLeast(1)) * 2
        val availableFrames = (limit - startPos) / bytesPerFrame
        if (availableFrames < 32) return

        val count = minOf(availableFrames, FftSpectrumAnalyzer.FFT_SIZE)
        for (i in 0 until count) {
            val offset = startPos + i * bytesPerFrame
            val sample = if (channelCount >= 2) {
                val l = buffer.getShort(offset) / 32768f
                val r = buffer.getShort(offset + 2) / 32768f
                (l + r) * 0.5f
            } else {
                buffer.getShort(offset) / 32768f
            }
            fftInputBuffer[i] = sample
        }
        for (i in count until FftSpectrumAnalyzer.FFT_SIZE) {
            fftInputBuffer[i] = 0f
        }
        val bands = FftSpectrumAnalyzer.computeBands(fftInputBuffer)
        onSpectrumUpdated?.invoke(bands)
    }

    override fun onFlush() {
        synchronized(lock) {
            eqFiltersL.forEach { it.resetState() }
            eqFiltersR.forEach { it.resetState() }
            bassFilterL.resetState()
            bassFilterR.resetState()
            crystalFilterL.resetState()
            crystalFilterR.resetState()
            reverbL.reset()
            reverbR.reset()
            agc.reset()
        }
    }

    private fun rebuildFiltersLocked() {
        val current = settings
        val freqs = if (current.is20Band) FREQUENCIES_20_BAND else FREQUENCIES_10_BAND
        val qFactor = if (current.is20Band) 2.8f else 1.4f

        if (eqFiltersL.size != freqs.size) {
            eqFiltersL = Array(freqs.size) { BiquadFilter() }
            eqFiltersR = Array(freqs.size) { BiquadFilter() }
        }

        val sr = sampleRateHz.coerceAtLeast(8000).toDouble()
        for (i in freqs.indices) {
            val gainDb = current.bandGainsDb.getOrElse(i) { 0f }.coerceIn(-12f, 12f).toDouble()
            val fc = freqs[i].toDouble().coerceAtMost(sr * 0.45)
            eqFiltersL[i].setPeakingEq(sr, fc, qFactor.toDouble(), gainDb)
            eqFiltersR[i].setPeakingEq(sr, fc, qFactor.toDouble(), gainDb)
        }

        val bassGainDb = (current.xBassLevel.coerceIn(0f, 1f) * 10f).toDouble()
        bassFilterL.setLowShelf(sr, 85.0, 0.707, bassGainDb)
        bassFilterR.setLowShelf(sr, 85.0, 0.707, bassGainDb)

        val crystalGainDb = (current.crystalizerLevel.coerceIn(0f, 1f) * 8.5f).toDouble()
        crystalFilterL.setHighShelf(sr, 6500.0.coerceAtMost(sr * 0.42), 0.707, crystalGainDb)
        crystalFilterR.setHighShelf(sr, 6500.0.coerceAtMost(sr * 0.42), 0.707, crystalGainDb)

        reverbL.configure(current.reverbPreset.roomSize, current.reverbPreset.damping)
        reverbR.configure(current.reverbPreset.roomSize, current.reverbPreset.damping)
    }

    private fun softLimit(x: Float): Float {
        return if (x > 0.9f || x < -0.9f) tanh(x.toDouble()).toFloat() else x
    }

    /**
     * Direct Form II Transposed Biquad IIR 필터 (Peaking EQ / Low-Shelf / High-Shelf).
     */
    internal class BiquadFilter {
        private var b0 = 1.0
        private var b1 = 0.0
        private var b2 = 0.0
        private var a1 = 0.0
        private var a2 = 0.0
        private var z1 = 0.0
        private var z2 = 0.0

        fun resetState() {
            z1 = 0.0
            z2 = 0.0
        }

        fun setPeakingEq(sampleRate: Double, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.01) {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)

            val a0 = 1.0 + alpha / a
            b0 = (1.0 + alpha * a) / a0
            b1 = (-2.0 * cosW0) / a0
            b2 = (1.0 - alpha * a) / a0
            a1 = (-2.0 * cosW0) / a0
            a2 = (1.0 - alpha / a) / a0
        }

        fun setLowShelf(sampleRate: Double, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.01) {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val a0 = (a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (2.0 * a * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (-2.0 * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        }

        fun setHighShelf(sampleRate: Double, freq: Double, q: Double, gainDb: Double) {
            if (abs(gainDb) < 0.01) {
                b0 = 1.0; b1 = 0.0; b2 = 0.0; a1 = 0.0; a2 = 0.0
                return
            }
            val a = 10.0.pow(gainDb / 40.0)
            val w0 = 2.0 * PI * freq / sampleRate
            val cosW0 = cos(w0)
            val sinW0 = sin(w0)
            val alpha = sinW0 / (2.0 * q)
            val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

            val a0 = (a + 1.0) - (a - 1.0) * cosW0 + twoSqrtAAlpha
            b0 = (a * ((a + 1.0) + (a - 1.0) * cosW0 + twoSqrtAAlpha)) / a0
            b1 = (-2.0 * a * ((a - 1.0) + (a + 1.0) * cosW0)) / a0
            b2 = (a * ((a + 1.0) + (a - 1.0) * cosW0 - twoSqrtAAlpha)) / a0
            a1 = (2.0 * ((a - 1.0) - (a + 1.0) * cosW0)) / a0
            a2 = ((a + 1.0) - (a - 1.0) * cosW0 - twoSqrtAAlpha) / a0
        }

        fun process(input: Float): Float {
            val x = input.toDouble()
            val y = b0 * x + z1
            z1 = b1 * x - a1 * y + z2
            z2 = b2 * x - a2 * y
            return if (y.isFinite()) y.toFloat() else 0f
        }
    }

    /**
     * 경량 Schroeder / Freeverb 스타일 공간 잔향 프로세서 (4 parallel Comb + 2 series Allpass).
     */
    internal class SchroederReverb(sampleRate: Int, stereoSpread: Int = 0) {
        private val scale = sampleRate.coerceAtLeast(8000) / 44100f
        private val combs = arrayOf(
            CombFilter(((1116 + stereoSpread) * scale).toInt().coerceAtLeast(16)),
            CombFilter(((1188 + stereoSpread) * scale).toInt().coerceAtLeast(16)),
            CombFilter(((1277 + stereoSpread) * scale).toInt().coerceAtLeast(16)),
            CombFilter(((1356 + stereoSpread) * scale).toInt().coerceAtLeast(16))
        )
        private val allpasses = arrayOf(
            AllpassFilter(((556 + stereoSpread) * scale).toInt().coerceAtLeast(16)),
            AllpassFilter(((441 + stereoSpread) * scale).toInt().coerceAtLeast(16))
        )

        fun configure(roomSize: Float, damping: Float) {
            val feedback = (0.55f + roomSize.coerceIn(0f, 1f) * 0.36f).coerceIn(0f, 0.92f)
            val damp = damping.coerceIn(0.05f, 0.9f)
            for (c in combs) {
                c.feedback = feedback
                c.damp = damp
            }
        }

        fun process(input: Float): Float {
            var sum = 0f
            for (c in combs) {
                sum += c.process(input * 0.25f)
            }
            var out = sum
            for (ap in allpasses) {
                out = ap.process(out)
            }
            return if (out.isFinite()) out else 0f
        }

        fun reset() {
            combs.forEach { it.reset() }
            allpasses.forEach { it.reset() }
        }

        private class CombFilter(size: Int) {
            private val buffer = FloatArray(size)
            private var idx = 0
            private var filterStore = 0f
            var feedback = 0.75f
            var damp = 0.4f

            fun process(input: Float): Float {
                val output = buffer[idx]
                filterStore = output * (1f - damp) + filterStore * damp
                buffer[idx] = input + filterStore * feedback
                idx = (idx + 1) % buffer.size
                return output
            }

            fun reset() {
                buffer.fill(0f)
                idx = 0
                filterStore = 0f
            }
        }

        private class AllpassFilter(size: Int) {
            private val buffer = FloatArray(size)
            private var idx = 0

            fun process(input: Float): Float {
                val bufOut = buffer[idx]
                val output = -input + bufOut
                buffer[idx] = input + bufOut * 0.5f
                idx = (idx + 1) % buffer.size
                return output
            }

            fun reset() {
                buffer.fill(0f)
                idx = 0
            }
        }
    }

    /**
     * 트랙 간 음량 편차를 부드럽게 평준화하는 실시간 RMS 엔벨로프 AGC.
     */
    internal class AutoGainController {
        private var envelope = 0.15f
        private var currentGain = 1.0f
        private val targetLevel = 0.22f

        fun computeGain(absSample: Float): Float {
            // 부드러운 어택/릴리즈 엔벨로프
            val coeff = if (absSample > envelope) 0.002f else 0.0002f
            envelope += coeff * (absSample - envelope)

            val desiredGain = if (envelope > 0.01f) {
                (targetLevel / envelope).coerceIn(0.45f, 2.2f)
            } else {
                1.0f
            }
            currentGain += 0.0005f * (desiredGain - currentGain)
            return currentGain
        }

        fun reset() {
            envelope = 0.15f
            currentGain = 1.0f
        }
    }
}
