package com.cowork.desktop.client

import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.Taskbar
import java.awt.Window
import java.awt.image.BufferedImage

internal fun updateWindowsTaskbarBadge(window: Window, count: Int) {
    if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true) || !Taskbar.isTaskbarSupported()) return
    val taskbar = Taskbar.getTaskbar()
    if (taskbar.isSupported(Taskbar.Feature.ICON_BADGE_IMAGE_WINDOW)) {
        taskbar.setWindowIconBadge(window, unreadBadgeImage(count))
    }
}

internal fun unreadBadgeImage(count: Int): BufferedImage? {
    if (count <= 0) return null
    val size = 32
    val label = if (count > 99) "99+" else count.toString()
    val height = 24
    val width = if (count < 10) height else 30
    val left = size - width - 1
    val top = 3
    val image = BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB)
    val graphics = image.createGraphics()
    try {
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        // 디자인 시스템 Counter: primary 바탕, 2px 계단 모서리
        graphics.color = Color(0xF1505D)
        val n = 2
        graphics.fillRect(left + n, top, width - 2 * n, height)
        graphics.fillRect(left, top + n, width, height - 2 * n)
        val font = Font("Segoe UI Semibold", Font.PLAIN, 18)
        val glyphs = font.createGlyphVector(graphics.fontRenderContext, label).outline
        val bounds = glyphs.bounds2D
        val scale = minOf(1.0, (width - 6) / bounds.width)
        graphics.translate(left + width / 2.0, top + height / 2.0)
        graphics.scale(scale, scale)
        graphics.translate(-bounds.centerX, -bounds.centerY)
        graphics.color = Color.WHITE
        graphics.fill(glyphs)
    } finally {
        graphics.dispose()
    }
    return image
}
