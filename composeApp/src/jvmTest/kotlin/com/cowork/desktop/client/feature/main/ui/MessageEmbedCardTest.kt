package com.cowork.desktop.client.feature.main.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageEmbedCardTest {
    @Test
    fun onlyAbsoluteWebLinksAreUsedForPreviewNavigationAndImages() {
        for (url in listOf("https://example.org/문서#목차", "HTTP://example.org:8080/i.png")) {
            assertEquals(url, url.asPreviewWebUrl())
        }
        for (url in listOf("file:///private", "mailto:me@example.org", "/image.png", "http:broken", "https://bad url")) {
            assertNull(url.asPreviewWebUrl())
        }
    }
}
