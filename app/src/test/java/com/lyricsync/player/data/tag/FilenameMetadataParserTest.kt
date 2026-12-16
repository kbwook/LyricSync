package com.lyricsync.player.data.tag

import org.junit.Assert.assertEquals
import org.junit.Test

class FilenameMetadataParserTest {

    @Test
    fun parsesStandardArtistDashTitleWithTrackNumberAndJunk() {
        val result = FilenameMetadataParser.parse(
            fileName = "01. IU - 밤편지 (Official MV) [320kbps].mp3",
            folderPath = "/storage/emulated/0/Music/Palette"
        )
        assertEquals("IU", result.artist)
        assertEquals("밤편지", result.title)
        assertEquals("Palette", result.album)
        assertEquals("1", result.trackNumber)
    }

    @Test
    fun parsesBracketGroupPrefix() {
        val result = FilenameMetadataParser.parse(
            fileName = "[NewJeans] Ditto (FLAC).flac",
            folderPath = "/storage/emulated/0/Download"
        )
        assertEquals("NewJeans", result.artist)
        assertEquals("Ditto", result.title)
    }

    @Test
    fun infersArtistAndAlbumFromParentFoldersWhenFilenameHasOnlyTitle() {
        val result = FilenameMetadataParser.parse(
            fileName = "03. Love wins all.flac",
            folderPath = "/storage/emulated/0/Music/IU/The Winning"
        )
        assertEquals("IU", result.artist)
        assertEquals("The Winning", result.album)
        assertEquals("Love wins all", result.title)
        assertEquals("3", result.trackNumber)
    }

    @Test
    fun infersArtistAndAlbumFromArtistDashAlbumFolder() {
        val result = FilenameMetadataParser.parse(
            fileName = "02 - Hype Boy.mp3",
            folderPath = "/storage/emulated/0/Music/NewJeans - New Jeans 1st EP"
        )
        assertEquals("NewJeans", result.artist)
        assertEquals("New Jeans 1st EP", result.album)
        assertEquals("Hype Boy", result.title)
        assertEquals("2", result.trackNumber)
    }

    @Test
    fun cleansTrackNumberAndJunkFromNoisyTitleTag() {
        assertEquals("Hotel California", FilenameMetadataParser.cleanTitleForSearch("02. Hotel California"))
        assertEquals("Hotel California", FilenameMetadataParser.cleanTitleForSearch("02. Hotel California (2013 Remaster).mp3"))
        assertEquals("밤편지", FilenameMetadataParser.cleanTitleForSearch("[01] 밤편지 (Official Audio) [320kbps]"))
        assertEquals(true, FilenameMetadataParser.hasTitleNoise("02. Hotel California"))
        assertEquals(false, FilenameMetadataParser.hasTitleNoise("Hotel California"))
    }
}
