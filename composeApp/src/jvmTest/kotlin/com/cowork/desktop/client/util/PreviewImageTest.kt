package com.cowork.desktop.client.util

import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.network.createHttpEngine
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PreviewImageTest {
    @Test
    fun downloadEnforcesFourMiBWithAndWithoutContentLength() = runBlocking {
        val limit = 4 * 1024 * 1024
        val bytes = png(2, 1).copyOf(limit + 1)
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun serve(path: String, size: Int, chunked: Boolean) {
            server.createContext(path) { exchange ->
                exchange.use {
                    it.responseHeaders.add("Content-Type", "image/png")
                    it.sendResponseHeaders(200, if (chunked) 0L else size.toLong())
                    it.responseBody.write(bytes, 0, size)
                }
            }
        }
        serve("/at-limit", limit, chunked = true)
        serve("/over-chunked", limit + 1, chunked = true)
        serve("/over-declared", limit + 1, chunked = false)
        server.start()
        try {
            val base = "http://127.0.0.1:${server.address.port}"
            createHttpClient(createHttpEngine()).use { client ->
                assertEquals(2, client.fetchPreviewImage("$base/at-limit")?.width)
                assertNull(client.fetchPreviewImage("$base/over-chunked"))
                assertNull(client.fetchPreviewImage("$base/over-declared"))
                assertNull(client.fetchPreviewImage("$base/missing"))
            }
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun decodingAcceptsFourMillionPixelsAndSkipsOversizedOrInvalidImages() {
        assertEquals(2000, decodePreviewImageBitmap(png(2000, 2000))?.width)
        assertNull(decodePreviewImageBitmap(png(2001, 2000)))
        assertNull(decodePreviewImageBitmap(byteArrayOf(1, 2, 3)))
    }

    private fun png(width: Int, height: Int): ByteArray = ByteArrayOutputStream().use { out ->
        ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_BYTE_BINARY), "png", out)
        out.toByteArray()
    }
}
