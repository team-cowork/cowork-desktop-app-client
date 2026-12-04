package com.cowork.desktop.client.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AppUpdateTest {
    @Test
    fun releaseTagIsAppVersion() {
        assertEquals("1.0.3", releaseTagVersion("v1.0.3"))
        assertEquals("1.10.0", releaseTagVersion("v1.10.0"))
        assertNull(releaseTagVersion("v20261204.2"))
        assertNull(releaseTagVersion("1.0.3"))
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewerVersion("1.0.1", "1.0.0"))
        assertTrue(isNewerVersion("1.0.10", "1.0.9"))
        assertTrue(isNewerVersion("1.1.0", "1.0.99"))
        assertTrue(isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(isNewerVersion("1.0.0", "1.0.0"))
        assertFalse(isNewerVersion("1.0.0", "1.0.1"))
    }
}
