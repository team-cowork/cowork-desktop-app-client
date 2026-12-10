package com.cowork.desktop.client.util

import androidx.compose.ui.graphics.toPixelMap
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageUtilsTest {
    @Test
    fun fitPxShrinksShortSideAndAveragesInsteadOfSkippingPixels() {
        val checker = png(512, 256) { x, y -> (x + y) % 2 == 0 }
        val image = decodeImageBitmap(checker, fitPx = 50)!!
        assertEquals(100, image.width)
        assertEquals(50, image.height)
        // 1px 체커보드를 5.12배 줄이면 전부 회색이어야 한다 (픽셀을 건너뛰는 샘플링이면 흑/백 얼룩이 나온다)
        val pixels = image.toPixelMap()
        val reds = (0 until image.height).flatMap { y -> (0 until image.width).map { x -> pixels[x, y].red } }
        assertTrue(reds.all { it in 0.35f..0.65f }, "red range=${reds.min()}..${reds.max()}")

        assertEquals(512, decodeImageBitmap(checker)!!.width)
        assertEquals(512, decodeImageBitmap(checker, fitPx = 1024)!!.width)
    }

    private fun png(width: Int, height: Int, white: (Int, Int) -> Boolean): ByteArray {
        val img = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until height) for (x in 0 until width) img.setRGB(x, y, if (white(x, y)) 0xFFFFFF else 0)
        return ByteArrayOutputStream().use { ImageIO.write(img, "png", it); it.toByteArray() }
    }
}
