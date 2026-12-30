import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_21)
        freeCompilerArgs.add("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api")
        freeCompilerArgs.add("-opt-in=androidx.compose.foundation.ExperimentalFoundationApi")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

dependencies {
    implementation(project(":sync-protocol"))

    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(compose.animation)
    implementation(compose.ui)

    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.collections.immutable)
    implementation(libs.material.color.utilities.jvm)

    implementation(libs.okhttp)
    implementation(libs.org.json)
    implementation(libs.jaudiotagger)
    implementation(libs.sqlite.jdbc)
    implementation(libs.jna)
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.transport.native.unixsocket)
    implementation(libs.kuromoji.core)
    implementation("com.atilika.kuromoji:kuromoji-ipadic:0.9.0")
    implementation(libs.pinyin4j.core)

    testImplementation(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
    testRuntimeOnly(libs.junitplatformlauncher)
}

compose.desktop {
    application {
        mainClass = "com.pixel.player.desktop.MainKt"
        jvmArgs(
            "-Dawt.useSystemAAFontSettings=on",
            "-Dswing.aatext=true",
            "-Dfile.encoding=UTF-8",
            "-Dskiko.renderApi=OPENGL",
            "-Dskiko.vsync.enabled=false",
            "-Dskiko.gpu.resourceCacheLimit=134217728",
            "-Xmx384m",
            "-XX:+UseG1GC",
            "-XX:MaxGCPauseMillis=25",
            "--enable-native-access=ALL-UNNAMED"
        )
        nativeDistributions {
            modules(
                "java.sql",
                "java.logging",
                "java.naming",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.security.auth",
                "jdk.unsupported"
            )
            targetFormats(TargetFormat.Deb, TargetFormat.AppImage)
            packageName = "PixelPlayerExtended"
            packageVersion = "1.1.0"
            description = "PixelPlayer Extended — Material 3 Expressive Music Player"
            vendor = "casha-cashu"
            linux {
                iconFile.set(project.file("src/main/resources/icons/pixelplayer_extended.png"))
                shortcut = true
                menuGroup = "AudioVideo;Audio;Player;"
            }
        }
    }
}

tasks.test {
    useJUnitPlatform()
    System.getProperty("pixelplayer.renderScreenshots")?.let {
        systemProperty("pixelplayer.renderScreenshots", it)
    }
    System.getProperty("pixelplayer.screenshotDir")?.let {
        systemProperty("pixelplayer.screenshotDir", it)
    }
}
