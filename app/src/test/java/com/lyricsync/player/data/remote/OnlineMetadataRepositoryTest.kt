package com.lyricsync.player.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineMetadataRepositoryTest {

    @Test
    fun extractRepresentativeLyricQuery_stripsLrcTimestampsAndCredits() {
        val raw = """
            [ti:Through the Night]
            [ar:IU]
            [00:01.00]작사 아이유
            [00:12.34]이 밤 그날의 반딧불을
            [00:18.50]당신의 창 가까이 보낼게요
            [00:25.10]음 사랑한다는 말이에요
            [00:31.00]나 우리의 첫 입맞춤을 떠올려
        """.trimIndent()

        val query = OnlineMetadataRepository.extractRepresentativeLyricQuery(raw)
        assertTrue(query != null && query.contains("당신의 창 가까이 보낼게요"))
        assertTrue(!query!!.contains("[00:"))
        assertTrue(!query.contains("작사"))
    }

    @Test
    fun extractRepresentativeLyricQuery_returnsNullForEmptyOrTooShort() {
        assertNull(OnlineMetadataRepository.extractRepresentativeLyricQuery(""))
        assertNull(OnlineMetadataRepository.extractRepresentativeLyricQuery("[00:01.00]La\n[00:02.00]Oh"))
    }

    @Test
    fun extractRepresentativeLyricQuery_handlesSingleCleanLine() {
        val query = OnlineMetadataRepository.extractRepresentativeLyricQuery("밤하늘의 별을 따서 너에게 줄래")
        assertEquals("밤하늘의 별을 따서 너에게 줄래", query)
    }
}
