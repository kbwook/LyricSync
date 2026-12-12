package com.lyricsync.player.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URI
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class WebDavEntry(
    val name: String,
    val fullUrl: String,
    val isDirectory: Boolean,
    val contentLength: Long = 0L
)

/**
 * OkHttp PROPFIND 기반 WebDAV 네트워크 브라우저 클라이언트.
 * NAS / Synology / Nextcloud / 로컬 WebDAV 서버의 폴더 및 오디오 파일 탐색을 지원합니다.
 */
class WebDavClient(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {
    companion object {
        private val AUDIO_EXTS = setOf("mp3", "flac", "m4a", "ogg", "wav", "opus", "aac", "wma", "ape", "wv")
        private val RESPONSE_BLOCK_REGEX = Regex("""<[^>]*:?response\b[^>]*>([\s\S]*?)</[^>]*:?response>""", RegexOption.IGNORE_CASE)
        private val HREF_REGEX = Regex("""<[^>]*:?href\b[^>]*>([^<]+)</[^>]*:?href>""", RegexOption.IGNORE_CASE)
        private val COLLECTION_REGEX = Regex("""<[^>]*:?collection\b""", RegexOption.IGNORE_CASE)
        private val LENGTH_REGEX = Regex("""<[^>]*:?getcontentlength\b[^>]*>(\d+)</[^>]*:?getcontentlength>""", RegexOption.IGNORE_CASE)

        fun isAudioFileName(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in AUDIO_EXTS
        }

        fun parsePropfindXml(baseUrl: String, xml: String): List<WebDavEntry> {
            val baseUri = runCatching { URI(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/") }.getOrNull()
                ?: return emptyList()
            val normalizedBasePath = baseUri.path.trimEnd('/')

            val entries = mutableListOf<WebDavEntry>()
            for (match in RESPONSE_BLOCK_REGEX.findAll(xml)) {
                val block = match.groupValues[1]
                val rawHref = HREF_REGEX.find(block)?.groupValues?.get(1)?.trim() ?: continue
                val resolved = runCatching { baseUri.resolve(rawHref) }.getOrNull() ?: continue
                val resolvedPath = resolved.path.trimEnd('/')
                // 현재 디렉토리 자기 자신 제외
                if (resolvedPath.equals(normalizedBasePath, ignoreCase = true)) continue

                val isDir = COLLECTION_REGEX.containsMatchIn(block) || rawHref.endsWith("/")
                val decodedName = runCatching {
                    URLDecoder.decode(resolvedPath.substringAfterLast('/'), "UTF-8")
                }.getOrElse { resolvedPath.substringAfterLast('/') }
                if (decodedName.isBlank()) continue

                if (!isDir && !isAudioFileName(decodedName)) continue

                val length = LENGTH_REGEX.find(block)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
                entries.add(
                    WebDavEntry(
                        name = decodedName,
                        fullUrl = resolved.toString(),
                        isDirectory = isDir,
                        contentLength = length
                    )
                )
            }
            return entries.sortedWith(compareByDescending<WebDavEntry> { it.isDirectory }.thenBy { it.name.lowercase() })
        }
    }

    suspend fun listDirectory(
        url: String,
        username: String = "",
        password: String = ""
    ): Result<List<WebDavEntry>> = withContext(Dispatchers.IO) {
        try {
            val propfindBody = """
                <?xml version="1.0" encoding="utf-8" ?>
                <D:propfind xmlns:D="DAV:">
                  <D:prop>
                    <D:resourcetype/>
                    <D:getcontentlength/>
                  </D:prop>
                </D:propfind>
            """.trimIndent().toRequestBody("application/xml; charset=utf-8".toMediaType())

            val builder = Request.Builder()
                .url(url)
                .method("PROPFIND", propfindBody)
                .header("Depth", "1")
                .header("User-Agent", "LyricSync/1.0")

            if (username.isNotBlank()) {
                builder.header("Authorization", Credentials.basic(username, password))
            }

            client.newCall(builder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 207) {
                    return@withContext Result.failure(IllegalStateException("WebDAV 오류 (HTTP ${resp.code})"))
                }
                val body = resp.body?.string().orEmpty()
                Result.success(parsePropfindXml(url, body))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
