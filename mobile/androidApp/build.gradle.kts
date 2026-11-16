import java.util.Properties

plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
    // AGP 9 trae Kotlin integrado: no aplicar org.jetbrains.kotlin.android.
}

/**
 * Web client ID de Google (no es secreto): `google.webClientId` en `mobile/local.properties` o la variable
 * `GOOGLE_WEB_CLIENT_ID`. Sin él, la app oculta "Continuar con Google". Ver docs/google-oauth.md.
 */
val googleWebClientId: String = run {
    val local = Properties().apply {
        rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
    }
    local.getProperty("google.webClientId") ?: System.getenv("GOOGLE_WEB_CLIENT_ID") ?: ""
}

android {
    namespace = "mana.mobile.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // No se puede cambiar después de publicar (architecture.md §8).
        applicationId = "mana.mobile.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"$googleWebClientId\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    flavorDimensions += "env"
    productFlavors {
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Maná App (dev)")
            // 10.0.2.2 = la PC desde el emulador. En un celular por USB: adb reverse tcp:8080 tcp:8080
            // y cambiar a http://localhost:8080.
            buildConfigField("String", "API_BASE_URL", "\"http://10.0.2.2:8080\"")
        }
        create("prod") {
            dimension = "env"
            resValue("string", "app_name", "Maná App")
            // TODO: reemplazar por el dominio real cuando exista el entorno productivo.
            buildConfigField("String", "API_BASE_URL", "\"https://api.mana.example\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(projects.shared)
    implementation(libs.androidx.activity.compose)
    implementation(libs.koin.android)
    debugImplementation(libs.compose.ui.tooling)
}
