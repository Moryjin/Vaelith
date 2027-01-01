import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:data"))

    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.sqlite.jdbc.crypt)
    implementation(libs.jna)
    implementation(libs.jna.platform)
    implementation(libs.pdfbox)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "com.moryjin.vaelith.desktop.app.MainKt"

        // Windows 11 desktop JVM tuning: low-pause G1GC for 60fps Skia, tight RAM ceiling, crisp HiDPI
        jvmArgs(
            "-XX:+UseG1GC",
            "-XX:MaxGCPauseMillis=20",
            "-XX:+UseStringDeduplication",
            "-Xms64m",
            "-Xmx768m",
            "-Dsun.java2d.dpiaware=true",
            "-Dfile.encoding=UTF-8",
        )

        nativeDistributions {
            val hostOs = System.getProperty("os.name").lowercase()
            when {
                hostOs.contains("win") -> targetFormats(TargetFormat.Msi, TargetFormat.Exe)
                hostOs.contains("linux") -> targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
                hostOs.contains("mac") -> targetFormats(TargetFormat.Dmg)
                else -> targetFormats(TargetFormat.Deb, TargetFormat.Rpm)
            }
            packageName = "Vaelith"
            packageVersion = "1.2.0"
            // Pure ASCII for Win32 PE FileDescription and Linux RPM/DEB metadata compatibility
            description = "Vaelith 1.2.0 Neon - Offline-First Arabic/RTL Knowledge Studio & SQLCipher Vault"
            vendor = "Moryjin"
            modules("java.sql", "java.desktop", "java.naming", "java.logging", "jdk.unsupported", "jdk.charsets")
            windows {
                iconFile.set(project.file("packaging/windows/vaelith.ico"))
                menuGroup = "Vaelith"
                upgradeUuid = "5F7E8D2A-9B4C-4F31-91A2-3E4C6F8B1024"
            }
            linux {
                iconFile.set(project.file("src/main/resources/icons/vaelith_a1_256.png"))
                packageName = "vaelith"
                debMaintainer = "Moryjin"
                menuGroup = "Office;Utility;"
                appCategory = "Office"
            }
        }
    }
}
