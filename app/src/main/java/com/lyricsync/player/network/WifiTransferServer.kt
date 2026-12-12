package com.lyricsync.player.network

import com.lyricsync.player.data.model.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLEncoder

/**
 * jetAudio+ 스타일 내장 Wi-Fi 파일 전송 HTTP 서버.
 * 같은 Wi-Fi 네트워크의 PC 웹 브라우저에서 폰의 음원 목록을 확인하고 다운로드할 수 있습니다.
 */
class WifiTransferServer(
    private val port: Int = 8080,
    private val tracksProvider: () -> List<AudioTrack>
) {
    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null

    val isRunning: Boolean get() = serverSocket != null && serverSocket?.isClosed == false

    fun getServerUrl(): String {
        val ip = resolveLocalWifiIp() ?: "127.0.0.1"
        return "http://$ip:$port"
    }

    fun start(scope: CoroutineScope): Result<String> {
        if (isRunning) return Result.success(getServerUrl())
        return try {
            val socket = ServerSocket(port)
            serverSocket = socket
            serverJob = scope.launch(Dispatchers.IO) {
                while (isActive && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) { handleClient(client) }
                }
            }
            Result.success(getServerUrl())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun stop() {
        serverJob?.cancel()
        serverJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val path = parts.getOrNull(1) ?: "/"

            // 나머지 헤더 소비
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            val out = s.getOutputStream()
            when {
                path == "/" -> sendIndexHtml(out)
                path.startsWith("/download/") -> {
                    val id = path.removePrefix("/download/").toLongOrNull()
                    val track = tracksProvider().find { it.id == id }
                    if (track != null && track.filePath.isNotBlank()) {
                        sendFile(out, File(track.filePath), track.displayName)
                    } else {
                        sendText(out, 404, "Not Found")
                    }
                }
                else -> sendText(out, 404, "Not Found")
            }
        }
    }

    private fun sendIndexHtml(out: OutputStream) {
        val tracks = tracksProvider()
        val rows = tracks.joinToString("\n") { t ->
            """
            <tr>
              <td>${escapeHtml(t.title)}</td>
              <td>${escapeHtml(t.artist)}</td>
              <td>${escapeHtml(t.formatLabel)}</td>
              <td><a href="/download/${t.id}">다운로드</a></td>
            </tr>
            """.trimIndent()
        }
        val html = """
            <!DOCTYPE html>
            <html lang="ko">
            <head>
              <meta charset="utf-8"/>
              <title>LyricSync Wi-Fi 파일 전송</title>
              <style>
                body { font-family: sans-serif; background:#0e0d16; color:#f5f4fa; padding:24px; }
                h1 { color:#8c6eff; }
                table { width:100%; border-collapse:collapse; margin-top:16px; }
                th, td { padding:10px; border-bottom:1px solid #2b2940; text-align:left; }
                a { color:#38bdf8; text-decoration:none; font-weight:bold; }
              </style>
            </head>
            <body>
              <h1>LyricSync Wi-Fi 파일 전송</h1>
              <p>총 ${tracks.size}곡</p>
              <table>
                <thead><tr><th>제목</th><th>가수</th><th>포맷</th><th>동작</th></tr></thead>
                <tbody>$rows</tbody>
              </table>
            </body>
            </html>
        """.trimIndent()
        val bytes = html.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun sendFile(out: OutputStream, file: File, downloadName: String) {
        if (!file.exists() || !file.canRead()) {
            sendText(out, 404, "File unreadable")
            return
        }
        val encodedName = URLEncoder.encode(downloadName, "UTF-8").replace("+", "%20")
        val header = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename*=UTF-8''$encodedName\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        file.inputStream().use { it.copyTo(out) }
        out.flush()
    }

    private fun sendText(out: OutputStream, status: Int, text: String) {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val header = "HTTP/1.1 $status Error\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        out.write(header.toByteArray(Charsets.US_ASCII))
        out.write(bytes)
        out.flush()
    }

    private fun escapeHtml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

    private fun resolveLocalWifiIp(): String? {
        return try {
            NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress }
                ?.hostAddress
        } catch (_: Exception) {
            null
        }
    }
}
