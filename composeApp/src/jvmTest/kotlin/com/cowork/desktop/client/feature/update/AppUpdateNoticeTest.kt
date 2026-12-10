package com.cowork.desktop.client.feature.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.use
import com.cowork.desktop.client.util.AppRelease
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class AppUpdateNoticeTest {
    private val release = AppRelease("v1.0.4", "1.0.4", "installer", "release")

    private fun ImageComposeScene.node(text: String) = semanticsOwners.single().getAllSemanticsNodes(true)
        .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    private fun ImageComposeScene.click(text: String) {
        val button = assertNotNull(node(text))
        assertTrue(assertNotNull(button.config[SemanticsActions.OnClick].action).invoke())
    }

    private suspend fun ImageComposeScene.renderUntil(done: () -> Boolean) {
        withTimeout(15_000) {
            do {
                render().close()
                delay(40)
            } while (!done())
        }
    }

    @Test
    fun startupNoticeCollapsesReopensAndInstallsOnlyOnRequest() = runBlocking {
        var checks = 0
        var installs = 0
        val download = CompletableDeferred<Unit>()
        val updates = AppUpdateState(this, "1.0.3", lookup = {
            checks++
            release
        }, install = {
            assertEquals(release, it)
            installs++
            if (installs == 1) {
                download.await()
                error("다운로드 실패")
            }
        })
        try {
            ImageComposeScene(440, 300) { AppUpdateNotice(updates, isConnected = true) }.use { scene ->
                scene.renderUntil { scene.node("지금 업데이트") != null }
                assertNotNull(scene.node("cowork 1.0.4 업데이트"))
                scene.renderUntil { scene.node("업데이트") != null }
                scene.click("업데이트")
                scene.renderUntil { scene.node("나중에") != null }
                scene.click("나중에")
                scene.renderUntil { scene.node("업데이트") != null }
                assertEquals(1, checks)
                assertEquals(0, installs)

                scene.click("업데이트")
                scene.renderUntil { scene.node("지금 업데이트") != null }
                scene.click("지금 업데이트")
                updates.installAvailable()
                scene.renderUntil { installs == 1 && updates.busy }
                download.complete(Unit)
                scene.renderUntil { scene.node("업데이트를 시작하지 못했습니다.") != null }
                scene.click("지금 업데이트")
                scene.renderUntil { installs == 2 && !updates.busy }
                assertNull(updates.failure)
            }
        } finally {
            download.complete(Unit)
        }
    }

    @Test
    fun reconnectChecksOnceAndACurrentVersionShowsNoNotice() = runBlocking {
        var online by mutableStateOf(false)
        var checks = 0
        val updates = AppUpdateState(this, release.version, lookup = {
            checks++
            release
        })
        ImageComposeScene(440, 300) { AppUpdateNotice(updates, online) }.use { scene ->
            scene.render().close()
            assertEquals(0, checks)
            online = true
            scene.renderUntil { updates.latest == release }
            assertNull(scene.node("업데이트"))
            assertNull(scene.node("지금 업데이트"))
            online = false
            scene.render().close()
            online = true
            scene.render().close()
            assertEquals(1, checks)
        }
    }
}
