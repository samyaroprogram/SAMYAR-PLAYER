plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    androidTarget()
    jvm("desktop")

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
        }

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.11.0")
            implementation("androidx.media3:media3-exoplayer:1.8.0")
            implementation("androidx.media3:media3-session:1.8.0")
        }

        getByName("desktopMain").dependencies {
            implementation(compose.desktop.currentOs)
            // Java Sound MP3 SPI adds MP3 decoding to the Windows desktop engine.
            implementation("com.googlecode.soundlibs:mp3spi:1.9.5.4")
        }
    }
}

android {
    namespace = "com.samyar.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.samyar.player"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

compose.desktop {
    application {
        mainClass = "com.samyar.player.MainKt"
        nativeDistributions {
            windows {
                iconFile.set(project.file("icons/samyar.ico"))
                menuGroup = "SAMYAR PLAYER"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7d0c5b1e-3a52-4c6e-9b1d-5a6f2f1e9a41"
            }
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe
            )
            packageName = "SAMYARPLAYER"
            packageVersion = "0.1.0"
            description = "Premium offline-first music player"
        }
    }
}
