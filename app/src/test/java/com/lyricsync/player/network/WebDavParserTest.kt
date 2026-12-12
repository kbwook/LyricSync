package com.lyricsync.player.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDavParserTest {

    @Test
    fun parsesWebDavPropfindXmlAndFiltersAudioAndDirectories() {
        val xml = """
            <?xml version="1.0" encoding="utf-8"?>
            <D:multistatus xmlns:D="DAV:">
              <D:response>
                <D:href>/music/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/music/KPop/</D:href>
                <D:propstat><D:prop><D:resourcetype><D:collection/></D:resourcetype></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/music/IU%20-%20Palette.flac</D:href>
                <D:propstat><D:prop><D:resourcetype/><D:getcontentlength>31457280</D:getcontentlength></D:prop></D:propstat>
              </D:response>
              <D:response>
                <D:href>/music/cover.jpg</D:href>
                <D:propstat><D:prop><D:resourcetype/><D:getcontentlength>102400</D:getcontentlength></D:prop></D:propstat>
              </D:response>
            </D:multistatus>
        """.trimIndent()

        val entries = WebDavClient.parsePropfindXml("http://192.168.0.10:5005/music/", xml)
        assertEquals(2, entries.size)
        // Directories sorted first
        assertTrue(entries[0].isDirectory)
        assertEquals("KPop", entries[0].name)
        assertFalse(entries[1].isDirectory)
        assertEquals("IU - Palette.flac", entries[1].name)
        assertEquals(31457280L, entries[1].contentLength)
    }
}
