package com.cowork.desktop.client.feature.auth

import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowsConsentMailboxTest {
    @Test
    fun `secondary launch queues consent before the primary reserves its receiver`() = withMailboxDirectory { directory ->
        WindowsConsentMailbox.open(directory).use { launcher ->
            assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(1), allowLocal = false))
        }
        WindowsConsentMailbox.open(directory).use { primary ->
            assertEquals(WindowsConsentMailbox.Delivery.Local, primary.route(id(2)))
            val delivered = mutableListOf<String>()
            primary.receive(delivered::add)
            assertEquals(listOf(id(1)), delivered)
        }
    }

    @Test
    fun `first consent starts locally and a link received during startup waits for the app`() = withMailboxDirectory { directory ->
        WindowsConsentMailbox.open(directory).use { starting ->
            assertEquals(WindowsConsentMailbox.Delivery.Local, starting.route(id(1)))
            WindowsConsentMailbox.open(directory).use { launcher ->
                assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(2)))
            }

            starting.receive { false }
            val delivered = mutableListOf<String>()
            starting.receive(delivered::add)
            starting.receive(delivered::add)
            assertEquals(listOf(id(2)), delivered)
        }
    }

    @Test
    fun `active receiver gets consent ids in order and pending duplicates coalesce`() = withMailboxDirectory { directory ->
        WindowsConsentMailbox.open(directory).use { running ->
            running.reserveReceiver()
            val delivered = mutableListOf<String>()
            WindowsConsentMailbox.open(directory).use { launcher ->
                assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(1)))
                running.receive(delivered::add)
                assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(2)))
                assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(2)))
                launcher.receive { error("The launch process does not own delivery") }
            }
            running.receive(delivered::add)
            assertEquals(listOf(id(1), id(2)), delivered)
        }
    }

    @Test
    fun `full mailbox rejects another launch while invalid records never reach the app`() = withMailboxDirectory { directory ->
        WindowsConsentMailbox.open(directory).use { running ->
            running.reserveReceiver()
            WindowsConsentMailbox.open(directory).use { launcher ->
                assertEquals(WindowsConsentMailbox.Delivery.Rejected, launcher.route("cowork://oauth/callback?code=secret"))
                repeat(WindowsConsentMailbox.CAPACITY) {
                    assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(it)))
                }
                assertEquals(WindowsConsentMailbox.Delivery.Rejected, launcher.route(id(100)))
            }
            val delivered = mutableListOf<String>()
            running.receive(delivered::add)
            assertEquals(List(WindowsConsentMailbox.CAPACITY, ::id), delivered)

            Files.writeString(directory.resolve("requests"), "cowork://oauth/callback?code=secret\n${id(100)}")
            running.receive(delivered::add)
            assertEquals(id(100), delivered.last())
            assertFalse(Files.exists(directory.resolve("requests")))
        }
    }

    @Test
    fun `next running instance claims delivery after the first closes`() = withMailboxDirectory { directory ->
        WindowsConsentMailbox.open(directory).use { first ->
            first.reserveReceiver()
            WindowsConsentMailbox.open(directory).use { launcher ->
                assertEquals(WindowsConsentMailbox.Delivery.Forwarded, launcher.route(id(1)))
            }
        }
        WindowsConsentMailbox.open(directory).use { next ->
            val delivered = mutableListOf<String>()
            next.receive(delivered::add)
            assertEquals(listOf(id(1)), delivered)
        }
    }

    @Test
    fun `windows creates and reopens a directory with only the current user ACL`() {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
        val domain = System.getenv("USERDOMAIN") ?: return
        val account = "$domain\\${System.getProperty("user.name")}"
        withMailboxDirectory { directory ->
            val privateDirectory = directory.toRealPath().resolve("private")
            assertEquals(privateDirectory, WindowsConsentMailbox.openPrivateDirectory(privateDirectory, account))
            assertEquals(privateDirectory, WindowsConsentMailbox.openPrivateDirectory(privateDirectory, account))
            WindowsConsentMailbox.open(privateDirectory).use { assertEquals(WindowsConsentMailbox.Delivery.Local, it.route(id(1))) }

            val invalid = Files.createFile(directory.resolve("file")).toRealPath()
            assertFailsWith<IOException> { WindowsConsentMailbox.openPrivateDirectory(invalid, account) }
        }
    }

    private fun id(index: Int) = index.toString(16).padStart(64, '0')

    private fun withMailboxDirectory(test: (Path) -> Unit) {
        val directory = Files.createTempDirectory("cowork-consent-test")
        try {
            test(directory)
        } finally {
            assertTrue(directory.toFile().deleteRecursively())
        }
    }
}
