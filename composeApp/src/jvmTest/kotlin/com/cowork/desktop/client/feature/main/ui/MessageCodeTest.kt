package com.cowork.desktop.client.feature.main.ui

import dev.snipme.highlights.model.SyntaxLanguage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MessageCodeTest {
    @Test
    fun resolvesShortAndFullLanguageNames() {
        assertEquals(SyntaxLanguage.KOTLIN, syntaxLanguage("kt"))
        assertEquals(SyntaxLanguage.KOTLIN, syntaxLanguage("Kotlin"))
        assertEquals(SyntaxLanguage.TYPESCRIPT, syntaxLanguage("ts"))
        assertNull(syntaxLanguage("json"))
        assertNull(syntaxLanguage(""))
        assertNull(syntaxLanguage(null))
    }
}
