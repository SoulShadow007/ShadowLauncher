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

    // Release signing is supplied only by the trusted CI job through environment variables.
    // Debug builds use Android's standard debug key and never need the production signing key.
    val signingPath = System.getenv("KEYSTORE_PATH")
    val signingStorePassword = System.getenv("KEYSTORE_PASSWORD")
    val signingKeyAlias = System.getenv("KEY_ALIAS")
    val signingKeyPassword = System.getenv("KEY_PASSWORD")
    val hasReleaseSigning = !signingPath.isNullOrBlank() &&
        !signingStorePassword.isNullOrBlank() &&
        !signingKeyAlias.isNullOrBlank() &&
        !signingKeyPassword.isNullOrBlank() &&
        file(signingPath).exists()

    signingConfigs {
        if (hasReleaseSigning) {
            create("pulse") {
                storeFile = file(signingPath!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // Keep debug builds independent from the production signing key.
        }
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("pulse")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("pulse")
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

    // Coil для GIF-фона
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("io.coil-kt:coil-gif:2.6.0")

    // Palette: цвет сияния под иконку приложения
    implementation("androidx.palette:palette:1.0.0")
}
