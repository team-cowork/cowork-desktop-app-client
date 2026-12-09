package com.cowork.desktop.client.feature.auth

import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.FileLock
import java.nio.channels.OverlappingFileLockException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.InvalidPathException
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.TRUNCATE_EXISTING
import java.nio.file.StandardOpenOption.WRITE
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryFlag
import java.nio.file.attribute.AclEntryPermission
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.nio.file.attribute.FileAttribute
import java.util.EnumSet

internal class WindowsConsentMailbox private constructor(
    private val directory: Path,
    private val receiver: FileChannel,
    private val queueAccess: FileChannel,
) : AutoCloseable {
    private val queueFile = directory.resolve("requests")
    private var receiverLock: FileLock? = null

    internal enum class Delivery { Local, Forwarded, Rejected }

    private fun claimReceiver(): Boolean {
        if (receiverLock?.isValid == true) return true
        receiverLock = receiver.tryExclusiveLock()
        return receiverLock != null
    }

    @Synchronized
    internal fun reserveReceiver() {
        try {
            claimReceiver()
        } catch (e: IOException) {
            logFailure(e)
        }
    }

    @Synchronized
    internal fun route(requestId: String, allowLocal: Boolean = true): Delivery {
        if (!consentRequestIdPattern.matches(requestId)) return Delivery.Rejected
        var otherReceiver = !allowLocal
        return try {
            if (allowLocal && claimReceiver()) return Delivery.Local
            otherReceiver = true
            repeat(50) {
                queueAccess.tryExclusiveLock()?.use {
                    // 큐 잠금을 기다리는 동안 다른 앱이 종료되면 이 실행에서 요청을 받는다.
                    if (allowLocal && claimReceiver()) return Delivery.Local
                    val queued = readQueue()
                    if (requestId in queued) return Delivery.Forwarded
                    if (queued.size >= CAPACITY) return Delivery.Rejected
                    writeQueue(queued + requestId)
                    return Delivery.Forwarded
                }
                Thread.sleep(20)
            }
            Delivery.Rejected
        } catch (e: IOException) {
            logFailure(e)
            if (otherReceiver) Delivery.Rejected else Delivery.Local
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            Delivery.Rejected
        }
    }

    @Synchronized
    internal fun receive(offer: (String) -> Boolean): Boolean {
        return try {
            if (!claimReceiver() || !Files.exists(queueFile, NOFOLLOW_LINKS)) return false
            queueAccess.tryExclusiveLock()?.use {
                val pending = readQueue()
                val remaining = pending.dropWhile(offer)
                if (pending.isEmpty() || remaining.size != pending.size) writeQueue(remaining)
                remaining.size != pending.size
            } ?: false
        } catch (e: IOException) {
            logFailure(e)
            false
        }
    }

    private fun readQueue(): List<String> {
        val bytes = try {
            Files.newInputStream(queueFile, NOFOLLOW_LINKS).use { it.readNBytes(MAX_QUEUE_BYTES + 1) }
        } catch (_: NoSuchFileException) {
            return emptyList()
        }
        if (bytes.size > MAX_QUEUE_BYTES) return emptyList()
        return bytes.toString(Charsets.US_ASCII).lineSequence()
            .filter(consentRequestIdPattern::matches)
            .distinct()
            .take(CAPACITY)
            .toList()
    }

    private fun writeQueue(requests: List<String>) {
        if (requests.isEmpty()) {
            Files.deleteIfExists(queueFile)
            return
        }
        val temporary = directory.resolve("requests.tmp")
        Files.writeString(
            temporary, requests.joinToString("\n"), Charsets.US_ASCII,
            CREATE, TRUNCATE_EXISTING, WRITE, NOFOLLOW_LINKS,
        )
        Files.move(temporary, queueFile, ATOMIC_MOVE, REPLACE_EXISTING)
    }

    @Synchronized
    override fun close() {
        try {
            receiver.close()
        } finally {
            queueAccess.close()
        }
    }

    companion object {
        internal const val CAPACITY = 16
        private const val MAX_QUEUE_BYTES = CAPACITY * 65
        private val logger = System.getLogger(WindowsConsentMailbox::class.java.name)

        internal fun openWindows(): WindowsConsentMailbox? {
            if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return null
            val localAppData = System.getenv("LOCALAPPDATA") ?: return null
            val domain = System.getenv("USERDOMAIN") ?: return null
            val account = "$domain\\${System.getProperty("user.name")}"
            return try {
                val profile = Path.of(localAppData).toRealPath()
                open(openPrivateDirectory(profile.resolve("cowork-oauth-consent"), account))
            } catch (e: IOException) {
                logFailure(e)
                null
            } catch (e: SecurityException) {
                logFailure(e)
                null
            } catch (e: InvalidPathException) {
                logFailure(e)
                null
            } catch (e: UnsupportedOperationException) {
                logFailure(e)
                null
            }
        }

        internal fun openPrivateDirectory(directory: Path, account: String): Path {
            val principal = directory.fileSystem.userPrincipalLookupService.lookupPrincipalByName(account)
            val rule = AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(principal)
                .setPermissions(EnumSet.allOf(AclEntryPermission::class.java))
                .setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT)
                .build()
            try {
                Files.createDirectory(directory, object : FileAttribute<List<AclEntry>> {
                    override fun name() = "acl:acl"
                    override fun value() = listOf(rule)
                })
            } catch (_: FileAlreadyExistsException) {
                // 다른 앱 실행에서 먼저 만들었으면 같은 ACL인지 확인한다.
            }
            if (!Files.isDirectory(directory, NOFOLLOW_LINKS) || directory.toRealPath() != directory) {
                throw IOException("동의 요청 전용 디렉터리가 아닙니다.")
            }
            val view = Files.getFileAttributeView(directory, AclFileAttributeView::class.java, NOFOLLOW_LINKS)
                ?: throw IOException("동의 요청 디렉터리에 Windows ACL을 사용할 수 없습니다.")
            if (view.owner != principal || view.acl != listOf(rule)) {
                throw IOException("동의 요청 디렉터리의 Windows ACL이 현재 사용자 전용이 아닙니다.")
            }
            return directory
        }

        internal fun open(directory: Path): WindowsConsentMailbox {
            val receiver = FileChannel.open(directory.resolve("receiver.lock"), CREATE, WRITE, NOFOLLOW_LINKS)
            try {
                val queue = FileChannel.open(directory.resolve("queue.lock"), CREATE, WRITE, NOFOLLOW_LINKS)
                return WindowsConsentMailbox(directory, receiver, queue)
            } catch (e: Exception) {
                receiver.close()
                throw e
            }
        }

        internal fun logRejected() {
            logger.log(System.Logger.Level.WARNING, "실행 중인 cowork 앱으로 동의 요청을 전달할 수 없습니다.")
        }

        private fun logFailure(error: Exception) {
            logger.log(System.Logger.Level.WARNING, "Windows 동의 요청 채널을 사용할 수 없습니다.", error)
        }
    }
}

private fun FileChannel.tryExclusiveLock(): FileLock? = try {
    tryLock()
} catch (_: OverlappingFileLockException) {
    null
}
