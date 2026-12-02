package com.cowork.desktop.client.feature.auth

import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import java.util.concurrent.TimeUnit

internal object WindowsCoworkProtocol {
    fun register() {
        if (!System.getProperty("os.name").startsWith("Windows", ignoreCase = true)) return
        val appPath = System.getProperty("jpackage.app-path") ?: return
        val windowsDir = System.getenv("SystemRoot") ?: return

        runCatching {
            val launcher = Path.of(appPath)
            if (!launcher.isAbsolute || !launcher.fileName.toString().equals("cowork.exe", ignoreCase = true) ||
                !Files.isRegularFile(launcher)
            ) return

            val script = """
                ${'$'}ErrorActionPreference = 'Stop'
                ${'$'}command = '"{0}" "%1"' -f ${'$'}env:COWORK_PROTOCOL_LAUNCHER
                ${'$'}registry = [Microsoft.Win32.Registry]::CurrentUser
                ${'$'}path = 'Software\Classes\cowork'
                ${'$'}existing = ${'$'}registry.OpenSubKey("${'$'}path\shell\open\command")
                ${'$'}scheme = ${'$'}registry.OpenSubKey(${'$'}path)
                if (${'$'}existing -and ${'$'}existing.GetValue('') -eq ${'$'}command -and
                    ${'$'}scheme -and (${'$'}scheme.GetValueNames() -contains 'URL Protocol')) { exit 0 }

                ${'$'}scheme = ${'$'}registry.CreateSubKey(${'$'}path)
                ${'$'}scheme.SetValue('', 'URL:cowork Protocol')
                ${'$'}scheme.SetValue('URL Protocol', '')
                ${'$'}open = ${'$'}scheme.CreateSubKey('shell\open\command')
                ${'$'}open.SetValue('', ${'$'}command)
            """.trimIndent()
            val encoded = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
            val builder = ProcessBuilder(
                Path.of(windowsDir, "System32", "WindowsPowerShell", "v1.0", "powershell.exe").toString(),
                "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden", "-EncodedCommand", encoded,
            ).redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD)
            builder.environment()["COWORK_PROTOCOL_LAUNCHER"] = launcher.toString()
            val process = builder.start()
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly()
                error("cowork URL 프로토콜 등록 시간 초과")
            }
            check(process.exitValue() == 0) { "cowork URL 프로토콜 등록 실패" }
        }.onFailure { failure ->
            System.getLogger(WindowsCoworkProtocol::class.java.name)
                .log(System.Logger.Level.WARNING, "cowork URL 프로토콜을 등록할 수 없습니다.", failure)
        }
    }
}
