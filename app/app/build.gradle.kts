import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Datos locales (no se suben al repositorio): ruta del SDK y datos públicos de Supabase.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.egrados.carlog"
    // Las librerías AndroidX actuales exigen compilar contra Android 17 (API 37).
    // targetSdk sigue en 36, que es lo que Google Play exige desde el 31/08/2026.
    compileSdk = 37
    buildToolsVersion = "36.1.0"

    defaultConfig {
        // Identificador provisional. Cambiarlo ANTES de la primera publicación en Play Store.
        applicationId = "com.egrados.carlog"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        // URL y clave pública (publishable) de Supabase. Son públicas por diseño: la seguridad
        // la da RLS en la base de datos. Nunca poner aquí la clave secret ni service_role.
        buildConfigField("String", "SUPABASE_URL", "\"${localProperties.getProperty("supabase.url", "")}\"")
        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"${localProperties.getProperty("supabase.publishableKey", "")}\"",
        )

        // Modo de desarrollo (solo depuración): usuario simulado para ver la app sin iniciar sesión.
        // Se activa únicamente desde la línea de comandos: gradlew -Pdev.fakeUserId=<uuid> ...
        // No se lee de local.properties, para que las compilaciones normales nunca lo activen.
        buildConfigField(
            "String",
            "DEV_USER_ID",
            "\"${providers.gradleProperty("dev.fakeUserId").getOrElse("")}\"",
        )

        // ID del cliente OAuth de tipo "Web" de Google Cloud (no es secreto). Se usa para el
        // inicio de sesión con Google. Ver documentacion/guia_fase0_google_supabase_celular.md.
        buildConfigField(
            "String",
            "GOOGLE_WEB_CLIENT_ID",
            "\"${localProperties.getProperty("google.webClientId", "")}\"",
        )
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

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            // Robolectric necesita los recursos de Android para probar Room en la JVM.
            isIncludeAndroidResources = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    // Room exporta el esquema de la base de datos para poder versionar y probar migraciones.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.hilt.work)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.storage)
    implementation(libs.ktor.client.okhttp)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core.ktx)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)
}
