import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    kotlin("plugin.compose")
    id("org.jetbrains.compose")
}

val appVersion = "0.1.${System.getenv("VERSION_CODE") ?: "1"}"


dependencies {
    implementation(project(":core"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    // Reads password-protected CAS statement PDFs on this PC (nothing is uploaded).
    implementation("org.apache.pdfbox:pdfbox:2.0.32")
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "io.github.akrishna87.sievr.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Exe)
            packageName = "Sievr"
            packageVersion = appVersion
            description = "Free stock screener for NSE and BSE"
            vendor = "Sievr"
            modules("java.net.http", "jdk.crypto.ec")
            windows {
                menuGroup = "Sievr"
                perUserInstall = true
                dirChooser = true
                // Stable id so each MSI upgrades the previous install.
                upgradeUuid = "6f1d1f5e-3b7a-4c0e-9d2a-5a4b7c1e9a10"
            }
        }
    }
}

tasks.test { useJUnit() }
