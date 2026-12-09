package com.cowork.desktop.client

import java.awt.Color
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WindowsTaskbarBadgeTest {
    @Test
    fun multiDigitBadgesExpandToTheLeft() {
        fun visibleColumns(count: Int): List<Int> {
            val image = requireNotNull(unreadBadgeImage(count))
            return (0 until image.width).filter { x -> image.getRGB(x, image.height / 2) ushr 24 != 0 }
        }

        val single = visibleColumns(1)
        val multiple = visibleColumns(12)
        assertTrue(multiple.first() < single.first())
        assertEquals(single.last(), multiple.last())
        assertEquals(multiple, visibleColumns(100))
    }

    @Test
    fun badgeClearsAtZeroAndDistinguishesCountsUpTo99() {
        assertNull(unreadBadgeImage(0))
        fun pixels(count: Int): IntArray {
            val image = requireNotNull(unreadBadgeImage(count))
            return image.getRGB(0, 0, image.width, image.height, null, 0, image.width)
        }

        val single = pixels(1)
        assertTrue(single.first() == 0 && Color.WHITE.rgb in single)
        assertFalse(single.contentEquals(pixels(2)))
        assertFalse(pixels(99).contentEquals(pixels(100)))
        assertContentEquals(pixels(100), pixels(Int.MAX_VALUE))
    }
}
