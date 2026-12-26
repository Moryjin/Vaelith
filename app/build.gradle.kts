plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.moryjin.moriyumi"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.moryjin.moriyumi"
        minSdk = 24
        targetSdk = 36
        versionCode = 80004
        versionName = "1.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    androidResources {
        localeFilters += listOf("en", "ar", "it", "tr", "fr", "de", "zh-rCN", "ja", "es", "pt-rBR", "ru", "ko")
    }

    signingConfigs {
        create("release") {
            val storePath = System.getenv("MORIYUMI_KEYSTORE_PATH")
            if (!storePath.isNullOrBlank()) {
                storeFile = file(storePath)
                storePassword = System.getenv("MORIYUMI_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("MORIYUMI_KEY_ALIAS")
                keyPassword = System.getenv("MORIYUMI_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            val hasReleaseKeystore = !System.getenv("MORIYUMI_KEYSTORE_PATH").isNullOrBlank()
            val allowUnsignedPrCi = project.findProperty("allowUnsignedReleaseCi")?.toString() == "true"
            signingConfig = when {
                hasReleaseKeystore -> signingConfigs.getByName("release")
                allowUnsignedPrCi -> null
                else -> {
                    // SEC-04: Never silently sign production release artifacts with a debug certificate!
                    // Keep benchmark/debug Gradle sync working, but fail fast when actually building release.
                    null
                }
            }
        }
        debug {
            isMinifyEnabled = false
        }
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".bench"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            versionNameSuffix = "-beta"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            isDebuggable = false
        }
    }

    // SEC-04: Fail fast if assembleRelease or bundleRelease is invoked without production signing keys
    // (unless explicitly building an unsigned PR verification artifact with -PallowUnsignedReleaseCi=true).
    gradle.taskGraph.whenReady {
        val buildingRealRelease = allTasks.any { t ->
            t.project.path == ":app" && (t.name == "assembleRelease" || t.name == "bundleRelease" || t.name == "packageRelease")
        }
        val hasReleaseKeystore = !System.getenv("MORIYUMI_KEYSTORE_PATH").isNullOrBlank()
        val allowUnsignedPrCi = project.findProperty("allowUnsignedReleaseCi")?.toString() == "true"
        if (buildingRealRelease && !hasReleaseKeystore && !allowUnsignedPrCi) {
            throw GradleException(
                "SEC-04: Release signing credentials (MORIYUMI_KEYSTORE_PATH) are required for :app:assembleRelease / :app:bundleRelease. " +
                    "Refusing to fall back to debug signing. Use :app:assembleBenchmark for local device benchmarks.",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,DEPENDENCIES,NOTICE,NOTICE.txt,LICENSE,LICENSE.txt}"
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:security"))
    implementation(project(":core:database"))
    implementation(project(":core:data"))
    implementation(project(":core:ui"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.pdfbox.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
