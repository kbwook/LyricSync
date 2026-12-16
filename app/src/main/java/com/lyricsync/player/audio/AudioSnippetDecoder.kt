package com.lyricsync.player.audio

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.lyricsync.player.data.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteOrder

/**
 * Android 내장 MediaExtractor + MediaCodec을 사용해
 * 오디오 파일(MP3/FLAC/M4A/OGG/WAV 등)의 보컬 구간 약 25초를
 * 온디바이스 Whisper AI 입력 규격(16kHz Mono Float PCM, -1.0..1.0)으로 고속 디코딩합니다.
 */
object AudioSnippetDecoder {

    const val TARGET_SAMPLE_RATE = 16_000
    private const val SNIPPET_DURATION_MS = 25_000L

    suspend fun decodeMono16k(
        context: Context,
        track: AudioTrack
    ): FloatArray? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            if (track.filePath.isNotBlank() && File(track.filePath).canRead()) {
                extractor.setDataSource(track.filePath)
            } else {
                extractor.setDataSource(context, track.contentUri, null)
            }

            var audioTrackIndex = -1
            var audioFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    audioFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || audioFormat == null) return@withContext null

            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            var srcSampleRate = audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var srcChannels = audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            val durationUs = if (audioFormat.containsKey(MediaFormat.KEY_DURATION)) {
                audioFormat.getLong(MediaFormat.KEY_DURATION)
            } else {
                track.durationMs * 1_000L
            }

            extractor.selectTrack(audioTrackIndex)

            // 전주(Intro)를 건너뛰고 보컬이 나올 확률이 높은 구간(약 22% 또는 25초 지점)으로 시크
            val startUs = when {
                durationUs > 90_000_000L -> 25_000_000L
                durationUs > 45_000_000L -> (durationUs * 0.22).toLong()
                else -> 0L
            }
            if (startUs > 0L) {
                extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
            }

            codec = MediaCodec.createDecoderByType(mime)
            codec.configure(audioFormat, null, null, 0)
            codec.start()

            val maxOutSamples = (TARGET_SAMPLE_RATE * (SNIPPET_DURATION_MS / 1000L)).toInt()
            val monoRaw = FloatArray(srcSampleRate * 28) // 최대 28초 버퍼
            var monoCount = 0

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val targetRawSamples = (srcSampleRate * (SNIPPET_DURATION_MS / 1000.0)).toInt()
                .coerceAtMost(monoRaw.size)

            while (!outputDone && monoCount < targetRawSamples) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val sampleSize = extractor.readSampleData(inBuf, 0)
                            if (sampleSize < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val pts = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, sampleSize, pts, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val newFmt = codec.outputFormat
                        if (newFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            srcSampleRate = newFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (newFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            srcChannels = newFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
                        }
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                            val totalShorts = shortBuf.remaining()
                            val frames = totalShorts / srcChannels
                            for (f in 0 until frames) {
                                if (monoCount >= targetRawSamples) break
                                var sum = 0f
                                for (c in 0 until srcChannels) {
                                    sum += shortBuf.get() / 32768f
                                }
                                monoRaw[monoCount++] = (sum / srcChannels).coerceIn(-1f, 1f)
                            }
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            if (monoCount < srcSampleRate * 2) return@withContext null

            resampleLinear(monoRaw, monoCount, srcSampleRate, TARGET_SAMPLE_RATE, maxOutSamples)
        } catch (_: Exception) {
            null
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun resampleLinear(
        input: FloatArray,
        inputLen: Int,
        srcRate: Int,
        dstRate: Int,
        maxDstSamples: Int
    ): FloatArray {
        if (srcRate == dstRate) {
            return input.copyOf(inputLen.coerceAtMost(maxDstSamples))
        }
        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val outLen = ((inputLen / ratio).toInt()).coerceIn(1, maxDstSamples)
        val out = FloatArray(outLen)
        for (i in 0 until outLen) {
            val srcPos = i * ratio
            val idx0 = srcPos.toInt().coerceIn(0, inputLen - 1)
            val idx1 = (idx0 + 1).coerceAtMost(inputLen - 1)
            val frac = (srcPos - idx0).toFloat()
            out[i] = input[idx0] + (input[idx1] - input[idx0]) * frac
        }
        return out
    }
}
