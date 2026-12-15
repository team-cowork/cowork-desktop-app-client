package com.cowork.desktop.client.feature.update

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.use
import com.cowork.desktop.client.feature.main.ui.SettingsIconButton
import com.cowork.desktop.client.feature.main.ui.UpdateSettingsPanel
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
class AppUpdateSettingsTest {
    private val release = AppRelease("v1.0.4", "1.0.4", "installer", "release")

    private fun ImageComposeScene.node(text: String) = semanticsOwners.single().getAllSemanticsNodes(true)
        .firstOrNull { node -> node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == text } == true }

    private fun ImageComposeScene.settingsButton(label: String) = semanticsOwners.single().getAllSemanticsNodes(true)
        .firstOrNull { label in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    private fun SemanticsNode.click() {
        assertTrue(assertNotNull(config[SemanticsActions.OnClick].action).invoke())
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
    fun availableUpdateMarksSettingsAndInstallsOnlyOnRequest() = runBlocking {
        var settingsOpen by mutableStateOf(false)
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
            ImageComposeScene(640, 300) {
                CompositionLocalProvider(LocalAppUpdates provides updates) {
                    CheckForAppUpdate(updates, isConnected = true)
                    if (settingsOpen) UpdateSettingsPanel() else SettingsIconButton { settingsOpen = true }
                }
            }.use { scene ->
                scene.renderUntil { scene.settingsButton("사용자 설정 · 업데이트 있음") != null }
                assertNull(scene.node("다운로드 및 설치"))
                assertEquals(1, checks)
                assertEquals(0, installs)

                assertNotNull(scene.settingsButton("사용자 설정 · 업데이트 있음")).click()
                scene.renderUntil { scene.node("다운로드 및 설치") != null }
                assertEquals(0, installs)
                assertNotNull(scene.node("다운로드 및 설치")).click()
                updates.installAvailable()
                scene.renderUntil { installs == 1 && updates.busy }
                download.complete(Unit)
                scene.renderUntil { scene.node("업데이트를 시작하지 못했습니다.") != null }
                assertNotNull(scene.node("다운로드 및 설치")).click()
                scene.renderUntil { installs == 2 && !updates.busy }
                assertNull(updates.failure)
            }
        } finally {
            download.complete(Unit)
        }
    }

    @Test
    fun reconnectChecksOnceAndACurrentVersionShowsNoBadge() = runBlocking {
        var online by mutableStateOf(false)
        var checks = 0
        val updates = AppUpdateState(this, release.version, lookup = {
            checks++
            release
        })
        ImageComposeScene(440, 300) {
            CompositionLocalProvider(LocalAppUpdates provides updates) {
                CheckForAppUpdate(updates, online)
                SettingsIconButton {}
            }
        }.use { scene ->
            scene.render().close()
            assertEquals(0, checks)
            online = true
            scene.renderUntil { updates.latest == release }
            assertNotNull(scene.settingsButton("사용자 설정"))
            assertNull(scene.settingsButton("사용자 설정 · 업데이트 있음"))
            online = false
            scene.render().close()
            online = true
            scene.render().close()
            assertEquals(1, checks)
        }
    }
}
