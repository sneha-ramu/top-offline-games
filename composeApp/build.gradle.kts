import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        val commonMain by getting {
            dependencies {
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.materialIconsExtended)
                implementation(compose.ui)
                implementation(compose.components.resources)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.9.0")
                implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
                implementation("org.jetbrains.kotlinx:kotlinx-datetime:0.6.1")
            }
        }

        val commonTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }

        val androidMain by getting {
            kotlin.srcDir("src/jvmSharedMain/kotlin")
            dependencies {
                implementation("androidx.activity:activity-compose:1.9.3")
                implementation("androidx.core:core-ktx:1.13.1")
                implementation("com.google.android.play:review-ktx:2.0.2")
                // Lets Android use the ready-made speed profiles that Compose ships (and ours, below) on a qa or release
                // install, so lists scroll at full speed from the first swipe instead of after the code warms up.
                implementation("androidx.profileinstaller:profileinstaller:1.3.1")
            }
        }

        val desktopMain by getting {
            kotlin.srcDir("src/jvmSharedMain/kotlin")
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.9.0")
            }
        }

        val desktopTest by getting {
            dependencies {
                implementation(kotlin("test"))
            }
        }

        val iosX64Main by getting
        val iosArm64Main by getting
        val iosSimulatorArm64Main by getting
        val iosMain by creating {
            dependsOn(commonMain)
            iosX64Main.dependsOn(this)
            iosArm64Main.dependsOn(this)
            iosSimulatorArm64Main.dependsOn(this)
        }
    }
}

android {
    namespace = "com.sneha.topofflinegames"
    buildFeatures { buildConfig = true }
    compileSdk = 36

    val androidSdkDir = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: "/opt/android-sdk"
    val ndkDir = file("$androidSdkDir/ndk")
    val hasAndroidNdk = ndkDir.exists() && (ndkDir.listFiles()?.isNotEmpty() == true)

    defaultConfig {
        applicationId = "com.sneha.topofflinegames"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        manifestPlaceholders["appLabel"] = "Top Offline Games"
        // Feature flag: the casino games (chips, slots, poker, bingo...) show in debug builds for testing,
        // and are hidden in the store build. They are kept in the code for the separate casino app.
        buildConfigField("boolean", "CASINO_GAMES", "true")

        if (hasAndroidNdk) {
            externalNativeBuild {
                cmake {
                    // Android 15+ & Google Play mandatory 16 KB ELF page-size alignment
                    arguments += listOf(
                        "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON",
                        "-DANDROID_STL=c++_static"
                    )
                }
            }
        }
    }

    packaging {
        jniLibs {
            // Package .so uncompressed at 16 KB ZIP boundary offsets for Android 15+ devices
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            buildConfigField("boolean", "CASINO_GAMES", "false")
        }
        // The build to judge real speed on a phone: shrunk and optimised by R8 like a store build, not debuggable,
        // with the speed profiles, and signed with the debug key so it installs straight from the computer.
        // It has its own id (".qa") and name, so it sits beside the debug app and never touches its saves.
        // After installing, `adb shell cmd package compile -f -m speed-profile com.sneha.topofflinegames.qa`
        // compiles the profiles at once (otherwise Android does it on its own while the phone is idle and charging).
        create("qa") {
            initWith(getByName("release"))
            isMinifyEnabled = true
            isShrinkResources = false
            isDebuggable = false
            applicationIdSuffix = ".qa"
            manifestPlaceholders["appLabel"] = "Top Games QA"
            buildConfigField("boolean", "CASINO_GAMES", "false")
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Our own speed profile for Home (src/androidMain/baselineProfiles), added to the ones the libraries bring.
    sourceSets.getByName("main").baselineProfiles.srcDir("src/androidMain/baselineProfiles")

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Conditionally compile native C++17 rigid-body physics & audio mixer when Android NDK is installed
    if (hasAndroidNdk) {
        externalNativeBuild {
            cmake {
                path = file("../cpp_engine/CMakeLists.txt")
                version = "3.22.1"
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.topgames.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Top Offline Games"
            packageVersion = "1.0.0"
            description = "50 Ad-Free Offline Classic, Board, Logic, Word, Card & Arcade Games with Thinking AI Bot"
            vendor = "Offline Pocket Desk"
            copyright = "© 2026 Offline Pocket Desk"
            modules("java.desktop")

            macOS {
                bundleID = "com.sneha.topofflinegames"
                dockName = "Top Offline Games"
                appCategory = "public.app-category.games"
            }

            windows {
                menuGroup = "Top Offline Games"
                shortcut = true
                perUserInstall = true
                upgradeUuid = "f14b8e92-7a31-4c28-91b5-88c3a2d4e501"
            }

            linux {
                shortcut = true
                appCategory = "Game"
            }
        }
    }
}
