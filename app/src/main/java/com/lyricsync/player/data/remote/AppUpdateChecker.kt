package com.lyricsync.player.data.remote

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class AppUpdateInfo(
    val latestVersion: String,
    val tagName: String,
    val releaseName: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: AppUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

/**
 * GitHub Releases API를 통해 LyricSync의 최신 버전을 확인하고
 * APK 다운로드 및 시스템 패키지 설치 인텐트를 생성하는 업데이터.
 */
class AppUpdateChecker(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val gson: Gson = Gson()
) {
    companion object {
        const val CREATOR_NAME = "kbwook"
        const val CREATOR_EMAIL = "kbwook@gmail.com"
        const val GITHUB_OWNER = "kbwook"
        const val GITHUB_REPO = "LyricSync"
        const val REPO_URL = "https://github.com/$GITHUB_OWNER/$GITHUB_REPO"
        const val RELEASES_PAGE_URL = "$REPO_URL/releases"
        private const val LATEST_RELEASE_API = "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

        /**
         * SemVer 문자열 비교 (예: "v1.9.0" vs "1.8.1" → 양수).
         */
        fun compareSemanticVersions(a: String, b: String): Int {
            val partsA = normalizeVersion(a)
            val partsB = normalizeVersion(b)
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val va = partsA.getOrElse(i) { 0 }
                val vb = partsB.getOrElse(i) { 0 }
                if (va != vb) return va.compareTo(vb)
            }
            return 0
        }

        private fun normalizeVersion(raw: String): List<Int> {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .split('.')
                .map { it.toIntOrNull() ?: 0 }
        }
    }

    suspend fun checkForUpdate(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(LATEST_RELEASE_API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "LyricSync/$currentVersion (Android)")
                .build()

            client.newCall(request).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckResult.Error(
                        "GitHub 릴리즈 정보를 조회할 수 없습니다. (비공개 저장소이거나 릴리즈가 없을 수 있습니다. 아래 버튼으로 GitHub에서 직접 확인해 주세요.)"
                    )
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("업데이트 확인 실패 (HTTP ${resp.code})")
                }

                val body = resp.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("GitHub 응답이 비어 있습니다.")
                }

                val release = gson.fromJson(body, GitHubReleaseDto::class.java)
                val tag = release.tagName?.trim().orEmpty()
                if (tag.isBlank()) {
                    return@withContext UpdateCheckResult.Error("유효한 릴리즈 버전 정보를 찾지 못했습니다.")
                }

                val latestClean = tag.removePrefix("v").removePrefix("V")
                if (compareSemanticVersions(latestClean, currentVersion) > 0) {
                    val apkAsset = release.assets.orEmpty()
                        .firstOrNull { it.name?.endsWith(".apk", ignoreCase = true) == true }
                    UpdateCheckResult.UpdateAvailable(
                        AppUpdateInfo(
                            latestVersion = latestClean,
                            tagName = tag,
                            releaseName = release.name?.ifBlank { "LyricSync $tag" } ?: "LyricSync $tag",
                            releaseNotes = release.body?.trim().orEmpty(),
                            htmlUrl = release.htmlUrl?.ifBlank { RELEASES_PAGE_URL } ?: RELEASES_PAGE_URL,
                            apkDownloadUrl = apkAsset?.browserDownloadUrl,
                            apkFileName = apkAsset?.name ?: "LyricSync-$tag-release.apk",
                            apkSizeBytes = apkAsset?.size ?: 0L
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion)
                }
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error("네트워크 오류로 업데이트를 확인하지 못했습니다: ${e.localizedMessage ?: e.javaClass.simpleName}")
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (Int) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val url = info.apkDownloadUrl ?: return@withContext null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val safeName = (info.apkFileName ?: "LyricSync-update.apk")
                .replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
            val targetFile = File(updatesDir, safeName)

            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "LyricSync/Android")
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val body = resp.body ?: return@withContext null
                val totalBytes = body.contentLength().takeIf { it > 0L } ?: info.apkSizeBytes
                var downloaded = 0L
                var lastReported = -1

                body.byteStream().use { input ->
                    targetFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (totalBytes > 0L) {
                                val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                                if (pct != lastReported) {
                                    lastReported = pct
                                    onProgress(pct)
                                }
                            }
                        }
                    }
                }
                onProgress(100)
                if (targetFile.exists() && targetFile.length() > 0L) targetFile else null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun createInstallIntent(context: Context, apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private data class GitHubReleaseDto(
        @SerializedName("tag_name") val tagName: String?,
        @SerializedName("name") val name: String?,
        @SerializedName("body") val body: String?,
        @SerializedName("html_url") val htmlUrl: String?,
        @SerializedName("assets") val assets: List<GitHubAssetDto>?
    )

    private data class GitHubAssetDto(
        @SerializedName("name") val name: String?,
        @SerializedName("browser_download_url") val browserDownloadUrl: String?,
        @SerializedName("size") val size: Long?
    )
}
