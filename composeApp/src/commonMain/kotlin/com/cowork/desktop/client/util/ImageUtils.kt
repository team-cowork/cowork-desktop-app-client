package com.cowork.desktop.client.util

import androidx.compose.ui.graphics.ImageBitmap

/**
 * [fitPx]를 주면 짧은 변이 fitPx가 되도록 디코딩 시점에 CPU에서 고품질로 줄인다.
 * 큰 원본을 그릴 때 줄이면 GPU 렌더러가 mipmap 없이 샘플링해 계단 현상이 생긴다.
 */
internal expect fun decodeImageBitmap(bytes: ByteArray, fitPx: Int? = null): ImageBitmap?
