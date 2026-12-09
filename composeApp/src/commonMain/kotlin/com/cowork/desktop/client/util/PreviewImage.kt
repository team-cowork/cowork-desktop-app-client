package com.cowork.desktop.client.util

import androidx.compose.ui.graphics.ImageBitmap
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.io.readByteArray

private const val MaxPreviewImageBytes = 4 * 1024 * 1024

internal suspend fun HttpClient.fetchPreviewImage(url: String): ImageBitmap? =
    prepareGet(url) {
        // 오류 응답도 크기 제한 전에 Ktor가 통째로 버퍼링하지 않도록 한다.
        expectSuccess = false
    }.execute { response ->
        if (!response.status.isSuccess() || (response.contentLength() ?: 0L) > MaxPreviewImageBytes) return@execute null
        val channel = response.bodyAsChannel()
        val body = channel.readBuffer(MaxPreviewImageBytes + 1)
        channel.closedCause?.let { throw it }
        if (body.size > MaxPreviewImageBytes) return@execute null
        decodePreviewImageBitmap(body.readByteArray())
    }

internal expect fun decodePreviewImageBitmap(bytes: ByteArray): ImageBitmap?
