package com.cowork.desktop.client

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopInstanceTest {
    @Test
    fun `second launch signals the first and a new launch takes over after exit`() {
        val directory = Files.createTempDirectory("cowork-instance-test")
        try {
            DesktopInstance(directory).use { first ->
                assertTrue(first.isPrimary)
                DesktopInstance(directory).use { second ->
                    assertFalse(second.isPrimary)
                    second.requestActivation()
                    second.requestActivation()
                }
                assertTrue(first.takeActivationRequest())
                assertFalse(first.takeActivationRequest())
            }
            DesktopInstance(directory).use { next ->
                assertTrue(next.isPrimary)
            }
        } finally {
            directory.toFile().deleteRecursively()
        }
    }
}
