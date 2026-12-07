package com.cowork.desktop.client.data.repository

import com.cowork.desktop.client.data.network.FakeAuthRepository
import com.cowork.desktop.client.data.network.FakeHttpEngine
import com.cowork.desktop.client.data.network.FakeResponse
import com.cowork.desktop.client.data.network.createHttpClient
import com.cowork.desktop.client.data.remote.PreferenceApi
import com.cowork.desktop.client.data.remote.UserApi
import com.cowork.desktop.client.domain.model.ChannelNotificationSettings
import com.cowork.desktop.client.domain.model.NotificationLevel
import com.cowork.desktop.client.domain.model.TextChannelSettingsUpdate
import com.cowork.desktop.client.domain.model.UserProfileUpdate
import com.cowork.desktop.client.domain.model.UserStatus
import com.cowork.desktop.client.domain.model.UserStatusUpdate
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

// cowork-user UserResponse (snake_case)
private const val USER_JSON = """{"id":1,"name":"홍길동","email":"a@b.c","status":"online","custom_status":"DO_NOT_DISTURB",
"status_message":"회의 중","status_expires_at":null,"nickname":null,"roles":[],"banner_color":"BLUE"}"""

class UserPreferenceContractTest {

    private fun engine(body: String) = FakeHttpEngine { FakeResponse(HttpStatusCode.OK, body) }

    private fun userRepository(engine: FakeHttpEngine) =
        DefaultUserRepository(FakeAuthRepository(), UserApi(createHttpClient(engine), "https://gw.test/api/user"))

    private fun preferenceRepository(engine: FakeHttpEngine) =
        DefaultPreferenceRepository(FakeAuthRepository(), PreferenceApi(createHttpClient(engine), "https://gw.test/api/preference"))

    @Test
    fun nullDataFallsBackToProfileFields() = runBlocking {
        val engine = engine("""{"code":200,"message":"OK","data":null,"id":7,"name":"Kim"}""")

        assertEquals(7L, userRepository(engine).getMyProfile()?.id)
    }

    @Test
    fun statusUpdateSendsCustomStatusAndKeepsExpiryWhenNotGiven() = runBlocking<Unit> {
        val engine = engine(USER_JSON)

        val profile = userRepository(engine).updateMyStatus(UserStatusUpdate("DO_NOT_DISTURB", message = "회의 중"))

        assertEquals("""{"custom_status":"DO_NOT_DISTURB","message":"회의 중"}""", engine.requests.single().body)
        assertEquals("DO_NOT_DISTURB", profile?.customStatus)
        assertEquals("BLUE", profile?.bannerColor)
    }

    @Test
    fun statusUpdateCanLeaveMessageUntouched() = runBlocking<Unit> {
        val engine = engine(USER_JSON)

        userRepository(engine).updateMyStatus(UserStatusUpdate("ONLINE", updateMessage = false))

        assertEquals("""{"custom_status":"ONLINE"}""", engine.requests.single().body)
    }

    @Test
    @Suppress("DEPRECATION")
    fun profileUpdateNeverSendsReadOnlyGithubId() = runBlocking<Unit> {
        val engine = engine(USER_JSON)

        userRepository(engine).updateMyProfile(UserProfileUpdate(nickname = "", githubId = "octo", clearGithubId = false))

        assertEquals("""{"nickname":""}""", engine.requests.single().body)
    }

    @Test
    fun accountStatusSendsExplicitNullExpiry() = runBlocking<Unit> {
        val engine = engine("""{"status":"ONLINE","status_expires_at":null}""")

        preferenceRepository(engine).updateAccountStatus(1, UserStatus.Online, expiresInHours = null)

        assertEquals("""{"status":"ONLINE","status_expires_at":null}""", engine.requests.single().body)
    }

    @Test
    fun notificationLevelIsReadAndWrittenWithMutedUntil() = runBlocking<Unit> {
        val engine = engine("""{"notification":false,"notification_level":"MENTIONS","muted_until":"2026-12-01T00:00:00Z"}""")
        val repository = preferenceRepository(engine)

        val loaded = repository.getChannelNotificationSettings(1, 9)
        repository.updateChannelNotificationSettings(1, 9, loaded.copy(level = NotificationLevel.None))

        assertEquals(ChannelNotificationSettings(NotificationLevel.Mentions, "2026-12-01T00:00:00Z"), loaded)
        assertEquals(
            """{"notification_level":"NONE","muted_until":"2026-12-01T00:00:00Z"}""",
            engine.requests.last().body,
        )
    }

    @Test
    fun legacyNotificationBooleanIsStillRead() = runBlocking<Unit> {
        val engine = engine("""{"notification":false}""")

        assertEquals(NotificationLevel.None, preferenceRepository(engine).getChannelNotificationSettings(1, 9).level)
    }

    @Test
    fun textChannelSettingsSendSlowmodeInsteadOfWebhook() = runBlocking<Unit> {
        val engine = engine("""{"slowmode_seconds":30}""")

        val settings = preferenceRepository(engine).updateTextChannelSettings(9, TextChannelSettingsUpdate(30))

        assertEquals("""{"slowmode_seconds":30}""", engine.requests.single().body)
        assertEquals(30, settings.slowmodeSeconds)
    }
}
