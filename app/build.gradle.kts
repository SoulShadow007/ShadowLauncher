plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.slimbox.pulselauncher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.slimbox.pulselauncher"
        minSdk = 24
        targetSdk = 34
        // Каждая CI-сборка получает уникальный versionCode. Для ветки разработки
        // добавляем суффикс, чтобы в настройках было видно установленный канал.
        val buildNumber = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 0
        versionCode = 1000 + buildNumber
        val isDevBuild = System.getenv("GITHUB_REF_NAME") == "ultimate-redesign"
        versionName = if (isDevBuild) "2.8.1-dev.$buildNumber" else "2.8.1"
    }

    // Release APKs must use the production key supplied by GitHub Actions secrets.
    // Local debug builds continue to use Android's standard debug key.
    val requestedTasks = gradle.startParameter.taskNames
    val releaseRequested = requestedTasks.any { taskName ->
        val task = taskName.substringAfterLast(":")
        task.contains("release", ignoreCase = true)
            || task.equals("build", ignoreCase = true)
            || task.equals("assemble", ignoreCase = true)
            || task.equals("bundle", ignoreCase = true)
    }
    val keystorePath = System.getenv("KEYSTORE_PATH")
    val keystorePassword = System.getenv("KEYSTORE_PASSWORD")
    val keyAliasValue = System.getenv("KEY_ALIAS")
    val keyPasswordValue = System.getenv("KEY_PASSWORD")
    val releaseSigningReady = !keystorePath.isNullOrBlank()
        && rootProject.file(keystorePath).isFile
        && !keystorePassword.isNullOrBlank()
        && !keyAliasValue.isNullOrBlank()
        && !keyPasswordValue.isNullOrBlank()

    if (releaseRequested && !releaseSigningReady) {
        throw GradleException(
            "Release signing is not configured. Provide KEYSTORE_PATH, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD."
        )
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("pulse") {
                storeFile = rootProject.file(keystorePath!!)
                storePassword = keystorePassword
                keyAlias = keyAliasValue
                keyPassword = keyPasswordValue
            }
        }
    }

    buildTypes {
        // Install the performance test build alongside production without touching its data.
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            // CI runners are recreated for every build, so their default debug
            // keystore changes and Android rejects updates to an installed debug APK.
            // Reuse the stable production certificate when CI secrets are available.
            if (releaseSigningReady) {
                signingConfig = signingConfigs.getByName("pulse")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = if (releaseSigningReady) {
                signingConfigs.getByName("pulse")
            } else {
                null
            }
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
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.10"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")

    // Надёжное аппаратное декодирование локальных видеофонов (MP4/H.264, HEVC и др.)
    implementation("androidx.media3:media3-exoplayer:1.3.1")
    implementation("androidx.media3:media3-ui:1.3.1")

    // Coil для GIF-фона
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-gif:2.6.0")

    // Palette: цвет сияния под иконку приложения
    implementation("androidx.palette:palette:1.0.0")
}
