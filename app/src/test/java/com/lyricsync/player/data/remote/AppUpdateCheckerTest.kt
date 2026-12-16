package com.lyricsync.player.data.remote

import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun compareVersions_handlesMajorMinorPatchAndPrefix() {
        assertTrue(AppUpdateChecker.compareSemanticVersions("v1.9.0", "1.8.0") > 0)
        assertTrue(AppUpdateChecker.compareSemanticVersions("1.10.0", "1.9.9") > 0)
        assertTrue(AppUpdateChecker.compareSemanticVersions("2.0.0", "1.99.99") > 0)
        assertTrue(AppUpdateChecker.compareSemanticVersions("v1.9.0", "1.9.0") == 0)
        assertTrue(AppUpdateChecker.compareSemanticVersions("1.8.5", "v1.9.0") < 0)
    }
}
