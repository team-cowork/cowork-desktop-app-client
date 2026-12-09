package com.cowork.desktop.client

import java.io.IOException
import java.nio.channels.FileChannel
import java.nio.channels.OverlappingFileLockException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE
import java.nio.file.StandardOpenOption.WRITE

internal class DesktopInstance private constructor(directory: Path) : AutoCloseable {
    private val activationFile = directory.resolve("activate")
    private val channel = FileChannel.open(
        Files.createDirectories(directory).resolve("instance.lock"), CREATE, WRITE, NOFOLLOW_LINKS,
    )
    val isPrimary: Boolean = try {
        channel.tryLock() != null
    } catch (_: OverlappingFileLockException) {
        false
    } catch (e: IOException) {
        channel.close()
        throw e
    }

    fun requestActivation() {
        try {
            Files.createFile(activationFile)
        } catch (_: FileAlreadyExistsException) {
            // The primary instance already has an activation request.
        }
    }

    fun takeActivationRequest(): Boolean = Files.deleteIfExists(activationFile)

    override fun close() {
        // Keep the lock file in place so every launch locks the same file.
        channel.close()
    }

    companion object {
        fun open(directory: Path): DesktopInstance? = try {
            DesktopInstance(directory)
        } catch (e: IOException) {
            System.getLogger(DesktopInstance::class.java.name)
                .log(System.Logger.Level.WARNING, "중복 실행 잠금을 초기화할 수 없습니다.", e)
            null
        }
    }
}
