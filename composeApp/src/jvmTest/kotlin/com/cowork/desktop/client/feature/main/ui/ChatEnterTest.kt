package com.cowork.desktop.client.feature.main.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.use
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
class ChatEnterTest {
    @Test
    fun shiftEnterInsertsNewlineAtCursorAndEnterSendsOnce() {
        var draft by mutableStateOf("첫째둘째")
        var isSending by mutableStateOf(true)
        val sent = mutableListOf<String>()
        val focus = FocusRequester()
        ImageComposeScene(240, 120) {
            ChatInput(
                value = draft,
                onValueChange = { draft = it },
                onSend = {
                    sent.add(draft)
                    draft = ""
                },
                placeholder = "",
                sendEnabled = !isSending,
                modifier = Modifier.focusRequester(focus),
            )
        }.use { scene ->
            fun press(key: Key, shift: Boolean = false) {
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyDown, isShiftPressed = shift))
                scene.sendKeyEvent(KeyEvent(key, KeyEventType.KeyUp, isShiftPressed = shift))
                scene.render().close()
            }

            scene.render().close()
            focus.requestFocus()
            press(Key.MoveHome)
            repeat(2) { press(Key.DirectionRight) }
            press(Key.Enter, shift = true)
            assertEquals("첫째\n둘째", draft)
            assertEquals(emptyList(), sent)

            press(Key.Enter)
            assertEquals(emptyList(), sent)
            isSending = false
            scene.render().close()
            press(Key.Enter)
            press(Key.Enter)
            assertEquals(listOf("첫째\n둘째"), sent)
            assertEquals("", draft)
        }
    }
}
