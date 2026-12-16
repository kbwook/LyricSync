package com.lyricsync.player.audio

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import com.lyricsync.player.data.model.AudioTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 온디바이스 Whisper Tiny (int8 ONNX, 다국어 지원) 가사 추출 엔진.
 * - APK 용량을 늘리지 않기 위해 모델 파일(~103MB)은 최초 1회 필요 시 다운로드합니다.
 * - 오디오 파일의 보컬 구간 25초를 16kHz Mono PCM으로 디코딩해 가사 일부 텍스트를 추출합니다.
 */
class OnDeviceWhisperRecognizer(private val context: Context) {

    companion object {
        private const val MODEL_DIR_NAME = "whisper_tiny_int8"
        private const val ENCODER_FILE = "tiny-encoder.int8.onnx"
        private const val DECODER_FILE = "tiny-decoder.int8.onnx"
        private const val TOKENS_FILE = "tiny-tokens.txt"

        private const val HF_BASE = "https://huggingface.co/csukuangfj/sherpa-onnx-whisper-tiny/resolve/main"
        private val MODEL_FILES = listOf(
            TOKENS_FILE to "$HF_BASE/$TOKENS_FILE",
            ENCODER_FILE to "$HF_BASE/$ENCODER_FILE",
            DECODER_FILE to "$HF_BASE/$DECODER_FILE"
        )

        private val HALLUCINATION_REGEX = Regex(
            """(\[.*?]|\(.*?\)|♪+|♬+|MBC|KBS|SBS|뉴스|구독|좋아요|감사합니다\.?|Thank you for watching\.?|Thanks for watching\.?)""",
            RegexOption.IGNORE_CASE
        )
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val mutex = Mutex()
    private var recognizer: OfflineRecognizer? = null

    private fun modelDir(): File = File(context.filesDir, MODEL_DIR_NAME)

    fun isModelReady(): Boolean {
        val dir = modelDir()
        return File(dir, ENCODER_FILE).let { it.exists() && it.length() > 1_000_000L } &&
            File(dir, DECODER_FILE).let { it.exists() && it.length() > 1_000_000L } &&
            File(dir, TOKENS_FILE).let { it.exists() && it.length() > 10_000L }
    }

    fun getInstalledModelSizeMb(): Int {
        if (!isModelReady()) return 0
        val bytes = modelDir().listFiles()?.sumOf { it.length() } ?: 0L
        return (bytes / (1024L * 1024L)).toInt()
    }

    suspend fun deleteModel() = withContext(Dispatchers.IO) {
        mutex.withLock {
            runCatching { recognizer?.release() }
            recognizer = null
            modelDir().deleteRecursively()
        }
    }

    /**
     * Hugging Face에서 Whisper Tiny int8 모델 3개 파일(~103MB)을 순차 다운로드합니다.
     */
    suspend fun downloadModel(
        onProgress: (percent: Int, statusText: String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val dir = modelDir().apply { mkdirs() }
        // 예상 총 크기 (~103.6 MB)
        val estimatedTotalBytes = 103_600_000L
        var downloadedSoFar = 0L

        try {
            for ((index, pair) in MODEL_FILES.withIndex()) {
                val (fileName, url) = pair
                val dst = File(dir, fileName)
                if (dst.exists() && dst.length() > 10_000L) {
                    downloadedSoFar += dst.length()
                    continue
                }
                val tmp = File(dir, "$fileName.tmp")
                onProgress(
                    ((downloadedSoFar * 100L) / estimatedTotalBytes).toInt().coerceIn(0, 99),
                    "AI 모델 다운로드 중 (${index + 1}/${MODEL_FILES.size}): $fileName"
                )

                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "LyricSync/Android")
                    .build()

                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        tmp.delete()
                        return@withContext false
                    }
                    val body = resp.body ?: return@withContext false
                    var lastPct = -1
                    body.byteStream().use { input ->
                        tmp.outputStream().use { output ->
                            val buf = ByteArray(32 * 1024)
                            while (true) {
                                val read = input.read(buf)
                                if (read <= 0) break
                                output.write(buf, 0, read)
                                downloadedSoFar += read
                                val pct = ((downloadedSoFar * 100L) / estimatedTotalBytes).toInt().coerceIn(0, 99)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    onProgress(pct, "AI 모델 다운로드 중 (${index + 1}/${MODEL_FILES.size}): $pct%")
                                }
                            }
                        }
                    }
                }
                if (dst.exists()) dst.delete()
                if (!tmp.renameTo(dst)) {
                    tmp.copyTo(dst, overwrite = true)
                    tmp.delete()
                }
            }
            onProgress(100, "온디바이스 AI 모델 준비 완료")
            isModelReady()
        } catch (_: Exception) {
            false
        }
    }

    /**
     * 오디오 파일에서 보컬 구간을 디코딩하고 Whisper AI로 가사 일부 텍스트를 추출합니다.
     */
    suspend fun extractLyricsSnippetFromAudio(track: AudioTrack): String? = withContext(Dispatchers.Default) {
        if (!isModelReady()) return@withContext null

        val samples = AudioSnippetDecoder.decodeMono16k(context, track) ?: return@withContext null
        if (samples.isEmpty()) return@withContext null

        mutex.withLock {
            val engine = getOrCreateRecognizer() ?: return@withLock null
            val stream = engine.createStream()
            try {
                stream.acceptWaveform(samples, AudioSnippetDecoder.TARGET_SAMPLE_RATE)
                engine.decode(stream)
                val rawText = engine.getResult(stream).text
                cleanTranscription(rawText)
            } catch (_: Exception) {
                null
            } finally {
                runCatching { stream.release() }
            }
        }
    }

    private fun getOrCreateRecognizer(): OfflineRecognizer? {
        recognizer?.let { return it }
        val dir = modelDir()
        return try {
            val whisperConfig = OfflineWhisperModelConfig(
                encoder = File(dir, ENCODER_FILE).absolutePath,
                decoder = File(dir, DECODER_FILE).absolutePath,
                language = "", // 한국어/영어/일본어 등 자동 감지
                task = "transcribe",
                tailPaddings = 0
            )
            val modelConfig = OfflineModelConfig(
                whisper = whisperConfig,
                tokens = File(dir, TOKENS_FILE).absolutePath,
                numThreads = Runtime.getRuntime().availableProcessors().coerceIn(2, 4),
                modelType = "whisper",
                provider = "cpu"
            )
            val recognizerConfig = OfflineRecognizerConfig(
                modelConfig = modelConfig,
                decodingMethod = "greedy_search"
            )
            OfflineRecognizer(assetManager = null, config = recognizerConfig).also {
                recognizer = it
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanTranscription(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(HALLUCINATION_REGEX, " ")
            .replace(Regex("""\s{2,}"""), " ")
            .trim()
        return cleaned.takeIf { it.length >= 6 }
    }
}
