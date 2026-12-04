package com.cowork.desktop.client.data.network

import io.ktor.client.engine.HttpClientEngineBase
import io.ktor.client.engine.HttpClientEngineConfig
import io.ktor.client.engine.callContext
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpProtocolVersion
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.headersOf
import io.ktor.util.date.GMTDate
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.InternalAPI
import java.util.concurrent.CopyOnWriteArrayList

/** ktor-client-mock 없이 요청을 기록하고 정해진 응답을 돌려주는 테스트용 엔진. */
class FakeHttpEngine(
    private val handler: suspend (RecordedRequest) -> FakeResponse,
) : HttpClientEngineBase("fake") {
    val requests = CopyOnWriteArrayList<RecordedRequest>()
    override val config = HttpClientEngineConfig()

    @InternalAPI
    override suspend fun execute(data: HttpRequestData): HttpResponseData {
        val body = (data.body as? OutgoingContent.ByteArrayContent)?.bytes()?.decodeToString().orEmpty()
        val request = RecordedRequest(data.url.toString(), data.headers, body, data.method)
        requests += request
        val response = handler(request)
        return HttpResponseData(
            statusCode = response.status,
            requestTime = GMTDate(),
            headers = response.headers,
            version = HttpProtocolVersion.HTTP_1_1,
            body = ByteReadChannel(response.body.encodeToByteArray()),
            callContext = callContext(),
        )
    }
}

data class RecordedRequest(val url: String, val headers: Headers, val body: String, val method: HttpMethod)

data class FakeResponse(
    val status: HttpStatusCode,
    val body: String,
    val headers: Headers = headersOf(HttpHeaders.ContentType, "application/json"),
)
