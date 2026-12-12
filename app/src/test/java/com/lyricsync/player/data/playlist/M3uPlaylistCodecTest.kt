package com.lyricsync.player.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class M3uPlaylistCodecTest {

    @Test
    fun parsesM3uEntriesIgnoringCommentsAndBlankLines() {
        val m3u = """
            #EXTM3U
            #PLAYLIST:My Favorites
            #EXTINF:240,IU - 밤편지
            /storage/emulated/0/Music/IU/밤편지.flac

            #EXTINF:185,NewJeans - Ditto
            C:\Music\NewJeans\Ditto.mp3
        """.trimIndent()

        val entries = M3uPlaylistCodec.parseEntries(m3u)
        assertEquals(2, entries.size)
        assertEquals("/storage/emulated/0/Music/IU/밤편지.flac", entries[0])
        assertEquals("C:\\Music\\NewJeans\\Ditto.mp3", entries[1])
    }

    @Test
    fun encodesStandardExtM3uHeaderAndPlaylistTag() {
        val encoded = M3uPlaylistCodec.encode("Driving Mix", emptyList())
        assertTrue(encoded.contains("#EXTM3U"))
        assertTrue(encoded.contains("#PLAYLIST:Driving Mix"))
    }
}
