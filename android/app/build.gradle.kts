plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.lena.study"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.lena.study"
        minSdk = 26
        targetSdk = 35
        val gitCommitCount = runCatching {
            val proc = ProcessBuilder("git", "rev-list", "--count", "HEAD")
                .directory(rootProject.projectDir.parentFile)
                .redirectErrorStream(true)
                .start()
            proc.inputStream.bufferedReader().readText().trim().toIntOrNull()
        }.getOrNull()
        val gitTagName = runCatching {
            val proc = ProcessBuilder("git", "describe", "--tags", "--abbrev=0")
                .directory(rootProject.projectDir.parentFile)
                .redirectErrorStream(true)
                .start()
            val text = proc.inputStream.bufferedReader().readText().trim()
            if (proc.waitFor() == 0 && text.isNotBlank()) text.removePrefix("v") else null
        }.getOrNull()
        val ciRunNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        versionCode = when {
            gitCommitCount != null && gitCommitCount > 0 -> 200 + gitCommitCount
            ciRunNumber != null -> 200 + ciRunNumber
            else -> 200
        }
        versionName = gitTagName ?: "3.3.0-native"

        ndk {
            abiFilters += "arm64-v8a"
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseStoreFile = System.getenv("LENA_KEYSTORE_PATH")
        ?.takeIf { it.isNotBlank() }
        ?.let(::file)
    val releaseStorePass = System.getenv("LENA_KEYSTORE_PASS")?.takeIf { it.isNotBlank() }
    val releaseKeyAlias = System.getenv("LENA_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val releaseKeyPass = System.getenv("LENA_KEY_PASS")?.takeIf { it.isNotBlank() } ?: releaseStorePass
    val hasReleaseSigning = releaseStoreFile != null &&
        releaseStoreFile.isFile &&
        releaseStorePass != null &&
        releaseKeyAlias != null &&
        releaseKeyPass != null

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePass
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPass
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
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

    androidResources {
        noCompress += listOf("webp")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.commons.compress)
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))

    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}
