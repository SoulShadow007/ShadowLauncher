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

    // Постоянный ключ подписи — иначе новая сборка не встанет поверх старой, а обновление кнопкой не сработает.
    // По умолчанию берётся ключ из репозитория (keystore/pulse.jks, приватный репозиторий);
    // переменные окружения KEYSTORE_* (секреты GitHub) имеют приоритет.
    signingConfigs {
        create("pulse") {
            val envPath = System.getenv("KEYSTORE_PATH")
            if (!envPath.isNullOrBlank() && file(envPath).exists()) {
                storeFile = file(envPath)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            } else {
                storeFile = rootProject.file("keystore/pulse.jks")
                storePassword = "gbPm9rckGmTlEwZOqx04"
                keyAlias = "pulse"
                keyPassword = "gbPm9rckGmTlEwZOqx04"
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("pulse")
        }
        release {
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
