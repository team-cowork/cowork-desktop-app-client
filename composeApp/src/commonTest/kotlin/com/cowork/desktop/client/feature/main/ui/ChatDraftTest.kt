package com.cowork.desktop.client.feature.main.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class ChatDraftTest {
    @Test
    fun successfulSendClearsOnlyTheSubmittedDraft() {
        val draft = ChatDraft()
        draft.edit("첫 메시지")
        val firstSend = draft.revision
        draft.edit("다음 메시지")
        draft.clearIfUnchanged(firstSend)
        assertEquals("다음 메시지", draft.text)

        draft.clearIfUnchanged(draft.revision)
        assertEquals("", draft.text)
    }

    @Test
    fun retypingTheSameTextDuringSendKeepsTheNewDraft() {
        val draft = ChatDraft()
        draft.edit("같은 문장")
        val firstSend = draft.revision
        draft.edit("")
        draft.edit("같은 문장")
        draft.clearIfUnchanged(firstSend)
        assertEquals("같은 문장", draft.text)
    }
}
