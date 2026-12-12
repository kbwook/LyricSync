package com.lyricsync.player.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderTreeHelperTest {

    @Test
    fun findsCommonRootAcrossNestedMusicFolders() {
        val paths = listOf(
            "/storage/emulated/0/Music/KPop/IU",
            "/storage/emulated/0/Music/KPop/NewJeans",
            "/storage/emulated/0/Music/Pop",
            "/storage/emulated/0/Music"
        )
        assertEquals("/storage/emulated/0/Music", FolderTreeHelper.findCommonRoot(paths))
    }

    @Test
    fun navigatesParentPathsSafelyWithoutEscapingRoot() {
        val root = "/storage/emulated/0/Music"
        assertEquals(
            "/storage/emulated/0/Music/KPop",
            FolderTreeHelper.parentPath("/storage/emulated/0/Music/KPop/IU", root)
        )
        assertEquals(
            "/storage/emulated/0/Music",
            FolderTreeHelper.parentPath("/storage/emulated/0/Music/KPop", root)
        )
        assertNull(FolderTreeHelper.parentPath("/storage/emulated/0/Music", root))
    }
}
