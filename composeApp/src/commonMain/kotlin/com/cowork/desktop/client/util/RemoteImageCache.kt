package com.cowork.desktop.client.util

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * URL 단위 LRU 메모리 캐시. 같은 URL 동시 요청은 하나의 fetch를 공유하고, null/예외 결과는 캐시하지 않는다.
 * 개수([maxEntries])와 바이트([maxBytes], [sizeOf]로 계산) 중 하나라도 넘으면 오래된 항목부터 버린다.
 */
class RemoteImageCache<V : Any>(
    private val maxEntries: Int,
    private val maxBytes: Long = Long.MAX_VALUE,
    private val sizeOf: (V) -> Long = { 0L },
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, V>() // 삽입 순서 = 오래된 순
    private val inFlight = HashMap<String, Deferred<V?>>()
    private var totalBytes = 0L

    init {
        require(maxEntries > 0)
    }

    /** 캐시 적중 시 즉시 반환(락 경합 중이면 null). 컴포지션 첫 프레임 깜빡임 방지용 */
    fun peek(key: String): V? {
        if (!mutex.tryLock()) return null
        return try {
            touch(key)
        } finally {
            mutex.unlock()
        }
    }

    suspend fun get(key: String, fetch: suspend (String) -> V?): V? {
        val deferred = mutex.withLock {
            touch(key)?.let { return it }
            // fetch는 호출자와 분리된 scope에서 실행 → 호출자 취소가 다른 대기자에게 전파되지 않음
            inFlight.getOrPut(key) {
                scope.async {
                    val value = runCatching { fetch(key) }.getOrNull()
                    mutex.withLock {
                        inFlight.remove(key)
                        if (value != null) {
                            entries.put(key, value)?.let { totalBytes -= sizeOf(it) }
                            totalBytes += sizeOf(value)
                            while (entries.size > maxEntries || totalBytes > maxBytes) {
                                entries.remove(entries.keys.first())?.let { totalBytes -= sizeOf(it) }
                            }
                        }
                    }
                    value
                }
            }
        }
        return deferred.await()
    }

    private fun touch(key: String): V? = entries.remove(key)?.also { entries[key] = it }
}
