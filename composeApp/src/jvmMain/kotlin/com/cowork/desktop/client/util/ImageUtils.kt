package com.cowork.desktop.client.util

import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data

internal actual fun decodeImageBitmap(bytes: ByteArray): ImageBitmap? =
    runCatching { bytes.decodeToImageBitmap() }.getOrNull()

private const val MaxPreviewImagePixels = 4_000_000L

internal actual fun decodePreviewImageBitmap(bytes: ByteArray): ImageBitmap? {
    val pixels = runCatching {
        Data.makeFromBytes(bytes).use { data ->
            Codec.makeFromData(data).use { it.width.toLong() * it.height }
        }
    }.getOrNull() ?: return null
    return if (pixels in 1..MaxPreviewImagePixels) decodeImageBitmap(bytes) else null
}
