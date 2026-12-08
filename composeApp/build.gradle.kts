import java.net.URI
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

val coworkAppVersion = providers.gradleProperty("coworkAppVersion")
    .orElse("1.0.0")
    .get()

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.composeHotReload)
    alias(libs.plugins.kotlinSerialization)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "com.cowork.desktop.client"
}

kotlin {
    jvm()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(compose.materialIconsExtended)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(projects.shared)
            // 0.41.0부터는 Kotlin 2.3.21 이상을 요구하므로 프로젝트 Kotlin 버전과 같은 0.40.0을 쓴다.
            implementation(libs.markdownRenderer.m3)
            // 코드 블록과 GitHub 코드 임베드의 구문 강조에 쓴다.
            implementation(libs.highlights)

            // Decompose
            implementation(libs.decompose.core)
            implementation(libs.decompose.compose)

            // MVIKotlin
            implementation(libs.mvikotlin.core)
            implementation(libs.mvikotlin.main)
            implementation(libs.mvikotlin.coroutines)

            // Koin
            implementation(libs.koin.core)
            implementation(libs.koin.compose)

            // Ktor Client
            implementation(libs.ktor.clientCore)
            implementation(libs.ktor.clientContentNegotiation)
            implementation(libs.ktor.clientLogging)
            implementation(libs.ktor.serializationJson)

            // Kotlinx
            implementation(libs.kotlinx.serializationJson)
            implementation(libs.kotlinx.coroutinesCore)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutinesSwing)
            implementation(libs.ktor.clientCio)
            implementation(libs.socketio.client)
            // Windows 11 창 모서리를 둥글게 요청하는 DWM 호출에 쓴다.
            implementation(libs.jna)
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.cowork.desktop.client.MainKt"
        // 설정의 업데이트 확인이 설치된 버전과 최신 릴리스를 비교한다.
        jvmArgs("-Dcowork.app.version=$coworkAppVersion")

        providers.environmentVariable("COWORK_GATEWAY_ORIGIN").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let {
            val origin = URI(it.removeSuffix("/"))
            require(origin.scheme == "https" && origin.host != null && origin.rawUserInfo == null &&
                origin.rawPath.isEmpty() && origin.rawQuery == null && origin.rawFragment == null
            ) { "COWORK_GATEWAY_ORIGIN must be an HTTPS origin without credentials, path, query or fragment" }
            jvmArgs("-Dcowork.gateway.origin=$origin")
        }

        // -Xdock:icon은 macOS JVM 전용 옵션 → 다른 OS에서는 JVM 기동 실패
        if (System.getProperty("os.name").lowercase().contains("mac")) {
            jvmArgs("-Xdock:icon=${project.file("icons/AppIcon.icns").absolutePath}")
        }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "cowork"
            packageVersion = coworkAppVersion
            vendor = "team-cowork"
            // Windows 패키지에서도 기존 로그인용 루프백 콜백 서버를 실행한다.
            modules("jdk.httpserver")

            macOS {
                iconFile.set(project.file("icons/AppIcon.icns"))
                bundleID = "com.cowork.desktop.client"
                infoPlist {
                    extraKeysRawXml = """
                        <key>CFBundleURLTypes</key>
                        <array>
                            <dict>
                                <key>CFBundleURLName</key>
                                <string>cowork OAuth Callback</string>
                                <key>CFBundleURLSchemes</key>
                                <array>
                                    <string>cowork</string>
                                </array>
                            </dict>
                        </array>
                    """.trimIndent()
                }
            }

            windows {
                iconFile.set(project.file("icons/AppIcon_windows.ico"))
                shortcut = true
                menu = true
                menuGroup = "cowork"
                // 사용자 폴더에 설치해 설치와 업데이트에 관리자 권한을 요구하지 않는다.
                perUserInstall = true
                // jpackage는 지정하지 않으면 제조사와 앱 이름으로 업그레이드 코드를 만든다.
                // 제조사를 지정하기 전 1.0.0 값으로 고정해 새 MSI가 기존 설치를 교체하게 한다.
                upgradeUuid = "C72E3128-4D0C-3D86-B93C-0205170A6BF0"
            }
        }

        buildTypes.release.proguard {
            isEnabled = false
        }
    }
}
