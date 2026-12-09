package com.cowork.desktop.client

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DesktopInstanceTest {
    @Test
    fun `instance lock is unavailable when a file occupies the instance directory`() {
        val file = Files.createTempFile("cowork-instance-test", ".tmp")
        try {
            assertNull(DesktopInstance.open(file))
        } finally {
            Files.delete(file)
        }
    }

    @Test
    fun `second launch signals the first and a new launch takes over after exit`() {
        val directory = Files.createTempDirectory("cowork-instance-test")
        try {
            assertNotNull(DesktopInstance.open(directory)).use { first ->
                assertTrue(first.isPrimary)
                assertNotNull(DesktopInstance.open(directory)).use { second ->
                    assertFalse(second.isPrimary)
                    second.requestActivation()
                    second.requestActivation()
                }
                assertTrue(first.takeActivationRequest())
                assertFalse(first.takeActivationRequest())
            }
            assertNotNull(DesktopInstance.open(directory)).use { next ->
                assertTrue(next.isPrimary)
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
