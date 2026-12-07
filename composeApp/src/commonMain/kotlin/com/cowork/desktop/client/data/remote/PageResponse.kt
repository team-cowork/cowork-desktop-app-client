package com.cowork.desktop.client.data.remote

import kotlinx.serialization.Serializable

@Serializable
internal data class PageResponse<T>(
    val content: List<T> = emptyList(),
    val totalElements: Long = 0,
    val totalPages: Int = 0,
    val number: Int = 0,
    val size: Int = 0,
)

internal suspend fun <T> fetchAllPages(fetch: suspend (page: Int) -> PageResponse<T>?): List<T> {
    val result = mutableListOf<T>()
    var page = 0
    while (true) {
        val pageData = fetch(page) ?: break
        result.addAll(pageData.content)
        if (page >= pageData.totalPages - 1) break
        page++
    }
    return result
}
