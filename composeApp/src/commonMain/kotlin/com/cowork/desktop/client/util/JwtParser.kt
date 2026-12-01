package com.cowork.desktop.client.util

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal data class JwtClaims(
    val accountId: Long? = null,
    val email: String? = null,
    /** DataGSM 학생 역할(`gsm_role`). 학생 정보가 없는 계정은 빈 문자열이다. */
    val role: String? = null,
)

@Serializable
private data class JwtPayload(
    val sub: String? = null,
    val email: String? = null,
    @SerialName("gsm_role")
    val gsmRole: String? = null,
    // 서버가 발급을 중단한 플랫폼 role. 구버전 토큰 호환용.
    val role: String? = null,
)

private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

@OptIn(ExperimentalEncodingApi::class)
internal fun parseJwtClaims(jwt: String): JwtClaims {
    val rawPayload = jwt.split(".").getOrNull(1) ?: return JwtClaims()
    return try {
        val padLength = (4 - rawPayload.length % 4) % 4
        val padded = rawPayload + "=".repeat(padLength)
        val decoded = Base64.UrlSafe.decode(padded)
        val payload = lenientJson.decodeFromString<JwtPayload>(decoded.decodeToString())
        JwtClaims(
            accountId = payload.sub?.toLongOrNull(),
            email = payload.email,
            role = payload.gsmRole ?: payload.role,
        )
    } catch (_: Exception) {
        JwtClaims()
    }
}
