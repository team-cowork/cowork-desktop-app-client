package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.TeamApi
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

private const val BASE = "https://gw.test/api/team"

// cowork-team TeamRoleResponse: permissions는 전체 권한 Map, isDefault는 필수.
private const val ROLE_JSON = """{"id":3,"teamId":1,"name":"Frontend","colorHex":"#5865F2","priority":10,"mentionable":true,
"permissions":{"manage_roles":true,"message_send":false},"createdAt":"2026-11-29T10:00:00","updatedAt":"2026-11-29T10:00:00","isDefault":false}"""

class DefaultTeamRepositoryTest {

    private fun wrapped(status: String, code: Int, data: String) =
        """{"status":"$status","code":$code,"message":"ok","data":$data}"""

    private fun repository(engine: FakeHttpEngine) =
        DefaultTeamRepository(FakeAuthRepository(), TeamApi(createHttpClient(engine), BASE), roleOperationPollIntervalMs = 0)

    @Test
    fun decodesRolePermissionsMapAndDefaultFlag() = runBlocking<Unit> {
        val engine = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, wrapped("200 OK", 200, "[$ROLE_JSON]")) }

        val role = repository(engine).getRoles(1).single()

        assertEquals(mapOf("manage_roles" to true, "message_send" to false), role.permissions)
        assertEquals(false, role.isDefault)
    }

    @Test
    fun createRoleSendsIdempotencyKeyAndPollsUntilSucceeded() = runBlocking<Unit> {
        var polls = 0
        val engine = FakeHttpEngine { req ->
            if (req.url.endsWith("/teams/1/roles")) {
                FakeResponse(HttpStatusCode.Accepted, wrapped("202 ACCEPTED", 202, """{"operationId":"op-1","status":"PENDING"}"""))
            } else {
                polls++
                val body = if (polls < 2) """{"operationId":"op-1","status":"PROCESSING"}"""
                else """{"operationId":"op-1","status":"SUCCEEDED","role":$ROLE_JSON}"""
                FakeResponse(HttpStatusCode.OK, wrapped("200 OK", 200, body))
            }
        }

        repository(engine).createRole(1, "Frontend", "#5865F2", 10, true, mapOf("manage_roles" to true))

        val create = engine.requests.first()
        assertNotNull(create.headers["Idempotency-Key"])
        assertTrue(create.body.contains(""""permissions":{"manage_roles":true}"""), create.body)
        assertEquals("$BASE/teams/1/role-operations/op-1", engine.requests.last().url)
        assertEquals(2, polls)
    }

    @Test
    fun failedRoleOperationSurfacesServerMessage() = runBlocking<Unit> {
        val engine = FakeHttpEngine {
            FakeResponse(
                HttpStatusCode.Accepted,
                wrapped("202 ACCEPTED", 202, """{"operationId":"op-2","status":"FAILED","errorCode":"FORBIDDEN","errorMessage":"권한 없음"}"""),
            )
        }

        val error = assertFailsWith<IllegalStateException> { repository(engine).deleteRole(1, 3) }
        assertEquals("권한 없음", error.message)
        assertNotNull(engine.requests.single().headers["Idempotency-Key"])
    }

    @Test
    fun iconUploadSendsTeamIdBeforeApplyingIcon() = runBlocking<Unit> {
        val engine = FakeHttpEngine { req ->
            val body = when {
                req.url.endsWith("/teams/icon/presigned") -> """{"uploadUrl":"https://s3.test/put","objectKey":"team-icons/1.png"}"""
                req.url.endsWith("/teams/icon/confirm") -> """{"iconUrl":"https://cdn.test/1.png"}"""
                req.url.endsWith("/teams/1/icon") -> """{"iconUrl":"https://cdn.test/1.png"}"""
                else -> ""
            }
            FakeResponse(HttpStatusCode.OK, body)
        }

        assertEquals("https://cdn.test/1.png", repository(engine).replaceTeamIcon(1, byteArrayOf(1), "image/png"))

        assertEquals("""{"teamId":1,"contentType":"image/png"}""", engine.requests.first().body)
        assertEquals("$BASE/teams/1/icon", engine.requests.last().url)
    }
}
