package com.lyricsync.player.data

import com.lyricsync.player.data.model.AudioTrack

data class FolderNode(
    val name: String,
    val fullPath: String,
    val totalTrackCount: Int,
    val tracks: List<AudioTrack>
)

data class FolderHierarchyLevel(
    val rootPath: String,
    val currentPath: String,
    val canGoUp: Boolean,
    val childFolders: List<FolderNode>,
    val directTracks: List<AudioTrack>
)

/**
 * 음원 파일의 folderPath를 기반으로 계층형(Hierarchy) 폴더 트리를 탐색하는 헬퍼.
 */
object FolderTreeHelper {

    fun normalize(path: String): String {
        return path.replace('\\', '/').trimEnd('/')
    }

    /**
     * 모든 트랙 경로의 공통 상위 루트 디렉토리를 계산합니다.
     * 예: `/storage/emulated/0/Music/IU`, `/storage/emulated/0/Download` -> `/storage/emulated/0`
     */
    fun findCommonRoot(folderPaths: Collection<String>): String {
        val valid = folderPaths.map { normalize(it) }.filter { it.isNotBlank() }.distinct()
        if (valid.isEmpty()) return ""
        if (valid.size == 1) {
            val single = valid.first()
            return single.substringBeforeLast('/', "").ifBlank { single }
        }

        val splitList = valid.map { it.split('/') }
        val minLen = splitList.minOf { it.size }
        val common = mutableListOf<String>()
        for (i in 0 until minLen) {
            val seg = splitList[0][i]
            if (splitList.all { it[i] == seg }) {
                common.add(seg)
            } else {
                break
            }
        }
        return common.joinToString("/").trimEnd('/')
    }

    /**
     * 지정된 currentPath에서의 직속 하위 폴더 목록과 현재 폴더 직속 음원 목록을 반환합니다.
     */
    fun getHierarchyLevel(
        tracks: List<AudioTrack>,
        requestedPath: String?
    ): FolderHierarchyLevel {
        val rootPath = findCommonRoot(tracks.map { it.folderPath })
        val current = requestedPath?.let { normalize(it) }
            ?.takeIf { it.isNotBlank() && (rootPath.isBlank() || it == rootPath || it.startsWith("$rootPath/")) }
            ?: rootPath

        val childMap = linkedMapOf<String, MutableList<AudioTrack>>()
        val directTracks = mutableListOf<AudioTrack>()

        for (track in tracks) {
            val trackDir = normalize(track.folderPath)
            if (trackDir == current) {
                directTracks.add(track)
                continue
            }
            val prefix = if (current.isBlank()) "" else "$current/"
            if (trackDir.startsWith(prefix)) {
                val remainder = trackDir.removePrefix(prefix)
                val firstChildSegment = remainder.substringBefore('/')
                if (firstChildSegment.isNotBlank()) {
                    val childFullPath = if (current.isBlank()) firstChildSegment else "$current/$firstChildSegment"
                    childMap.getOrPut(childFullPath) { mutableListOf() }.add(track)
                }
            }
        }

        val childFolders = childMap.entries
            .map { (fullPath, list) ->
                FolderNode(
                    name = fullPath.substringAfterLast('/'),
                    fullPath = fullPath,
                    totalTrackCount = list.size,
                    tracks = list
                )
            }
            .sortedBy { it.name.lowercase() }

        val canGoUp = current != rootPath && current.length > rootPath.length
        return FolderHierarchyLevel(
            rootPath = rootPath,
            currentPath = current,
            canGoUp = canGoUp,
            childFolders = childFolders,
            directTracks = directTracks
        )
    }

    fun parentPath(currentPath: String, rootPath: String): String? {
        val cur = normalize(currentPath)
        val root = normalize(rootPath)
        if (cur == root || cur.length <= root.length) return null
        val parent = cur.substringBeforeLast('/', "")
        return if (parent.length <= root.length) root else parent
    }
}
