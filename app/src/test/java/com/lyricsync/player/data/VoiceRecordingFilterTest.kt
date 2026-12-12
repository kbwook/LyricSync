package com.lyricsync.player.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceRecordingFilterTest {

    @Test
    fun detectsVoiceAndCallRecordingPaths() {
        assertTrue(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/Recordings/Voice Recorder"))
        assertTrue(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/Call"))
        assertTrue(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/음성녹음"))
        assertTrue(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/Recordings/통화녹음"))
    }

    @Test
    fun allowsNormalMusicFolders() {
        assertFalse(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/Music/IU"))
        assertFalse(MediaLibraryRepository.isVoiceRecordingPath("/storage/emulated/0/Download/FLAC"))
    }
}
