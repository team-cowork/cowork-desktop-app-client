package com.cowork.desktop.client.util

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemoteImageCacheTest {

    @Test
    fun cacheHitDoesNotFetchAgain() = runBlocking {
        val cache = RemoteImageCache<String>(maxEntries = 4)
        val calls = AtomicInteger()
        val fetch: suspend (String) -> String? = { calls.incrementAndGet(); "img:$it" }

        assertEquals("img:a", cache.get("a", fetch))
        assertEquals("img:a", cache.get("a", fetch))
        assertEquals("img:a", cache.peek("a"))
        assertEquals(1, calls.get())
    }

    @Test
    fun evictsLeastRecentlyUsedEntry() = runBlocking {
        val cache = RemoteImageCache<String>(maxEntries = 2)
        val fetch: suspend (String) -> String? = { "img:$it" }

        cache.get("a", fetch)
        cache.get("b", fetch)
        cache.get("a", fetch) // a 갱신 → b가 가장 오래됨
        cache.get("c", fetch)

        assertEquals("img:a", cache.peek("a"))
        assertNull(cache.peek("b"))
        assertEquals("img:c", cache.peek("c"))
    }

    @Test
    fun evictsOldestEntriesWhenByteBudgetExceeded() = runBlocking {
        val cache = RemoteImageCache<String>(maxEntries = 10, maxBytes = 10, sizeOf = { it.length.toLong() })
        val fetch: suspend (String) -> String? = { it }

        cache.get("aaaa", fetch)
        cache.get("bbbb", fetch)
        cache.get("cccc", fetch) // 12바이트 → 가장 오래된 aaaa 제거

        assertNull(cache.peek("aaaa"))
        assertEquals("bbbb", cache.peek("bbbb"))
        assertEquals("cccc", cache.peek("cccc"))
    }

    @Test
    fun concurrentRequestsShareOneFetch() = runBlocking {
        val cache = RemoteImageCache<String>(maxEntries = 4)
        val calls = AtomicInteger()
        val gate = CompletableDeferred<Unit>()
        val fetch: suspend (String) -> String? = { calls.incrementAndGet(); gate.await(); "img:$it" }

        val results = List(5) { async { cache.get("a", fetch) } }
        yield() // 5개 요청이 모두 in-flight 상태에 진입한 뒤 fetch 완료
        gate.complete(Unit)

        assertEquals(List(5) { "img:a" }, results.awaitAll())
        assertEquals(1, calls.get())
    }

    @Test
    fun failedFetchIsNotCached() = runBlocking {
        val cache = RemoteImageCache<String>(maxEntries = 4)
        val calls = AtomicInteger()

        assertNull(cache.get("a") { calls.incrementAndGet(); throw IllegalStateException("network") })
        assertNull(cache.get("a") { calls.incrementAndGet(); null })
        assertNull(cache.peek("a"))
        assertEquals("img:a", cache.get("a") { calls.incrementAndGet(); "img:$it" })
        assertEquals(3, calls.get())
    }
}
