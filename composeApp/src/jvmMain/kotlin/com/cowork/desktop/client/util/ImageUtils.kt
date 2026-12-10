package com.cowork.desktop.client.util

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.Data
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import kotlin.math.roundToInt

internal actual fun decodeImageBitmap(bytes: ByteArray, fitPx: Int?): ImageBitmap? = runCatching {
    if (fitPx == null) return@runCatching bytes.decodeToImageBitmap()
    Image.makeFromEncoded(bytes).use { image ->
        val scale = fitPx.toFloat() / minOf(image.width, image.height)
        if (scale >= 1f) return@runCatching image.toComposeImageBitmap()
        val bitmap = Bitmap().apply {
            allocN32Pixels((image.width * scale).roundToInt().coerceAtLeast(1), (image.height * scale).roundToInt().coerceAtLeast(1))
        }
        // 삼선형(mipmap) 샘플링: 몇 배로 줄여도 픽셀을 건너뛰지 않고 평균 낸다
        image.scalePixels(bitmap.peekPixels()!!, FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), false)
        bitmap.setImmutable().asComposeImageBitmap()
    }
}.getOrNull()

private const val MaxPreviewImagePixels = 4_000_000L

internal actual fun decodePreviewImageBitmap(bytes: ByteArray): ImageBitmap? {
    val pixels = runCatching {
        Data.makeFromBytes(bytes).use { data ->
            Codec.makeFromData(data).use { it.width.toLong() * it.height }
        }
    }.getOrNull() ?: return null
    return if (pixels in 1..MaxPreviewImagePixels) decodeImageBitmap(bytes) else null
}
