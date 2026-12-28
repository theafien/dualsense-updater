import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "dev.dualsense.update.app"
    compileSdk = 37

    defaultConfig {
        // Provisório: definir o identificador oficial antes de publicar.
        applicationId = "dev.dualsense.update"
        minSdk = 31
        targetSdk = 36
        versionCode = 10
        versionName = "0.3.0"
        buildConfigField(
            "boolean", "FLASH_ENABLED",
            providers.gradleProperty("dualsense.flashEnabled").getOrElse("false").toBooleanStrict().toString(),
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Dex comprimido: o APK de teste fica pequeno o bastante para enviar.
    packaging { dex { useLegacyPackaging = true } }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { jvmTarget = JvmTarget.JVM_17 }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":firmware"))
    implementation(project(":transport-usb"))
    implementation(project(":transport-bt"))
    implementation(project(":update-service"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.tooling.preview)
    debugImplementation(libs.compose.tooling)

    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.navigation)
    implementation(libs.androidx.datastore)
    implementation(libs.coroutines.android)
}
