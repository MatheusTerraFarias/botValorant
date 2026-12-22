import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Notificações empurradas (Firebase): o google-services.json fica fora do git; sem ele o app compila e roda,
// só sem o recebimento de notificações pelo servidor.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

// Chave de assinatura do APK de release. O arquivo fica fora do git
// (app-android/keystore.properties); sem ele, o release sai sem assinatura.
val assinatura = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { arquivo ->
    Properties().apply { arquivo.inputStream().use { load(it) } }
}

// URL pública do Supabase (não é segredo), lida de ../supabase.env (fora do git).
// Só a SUPABASE_URL é lida; a chave nunca entra no build. Sem o arquivo, o app não checa atualização.
val supabaseUrl: String = rootProject.file("../supabase.env").takeIf { it.exists() }
    ?.readLines()
    ?.map { it.trim() }
    ?.firstOrNull { it.startsWith("SUPABASE_URL=") }
    ?.substringAfter("=")
    ?.trim()
    ?.trim('"', '\'')
    ?.trimEnd('/')
    ?: ""
val atualizacaoUrl = if (supabaseUrl.isBlank()) "" else "$supabaseUrl/storage/v1/object/public/app/"

android {
    namespace = "br.lojavava"
    compileSdk = 36

    defaultConfig {
        applicationId = "br.lojavava"
        minSdk = 26
        targetSdk = 36
        versionCode = 28
        versionName = "1.12.0"
        buildConfigField("String", "PAINEL_URL", "\"https://painel-valorant.vercel.app\"")
        buildConfigField("String", "ATUALIZACAO_URL", "\"$atualizacaoUrl\"")
    }

    if (assinatura != null) {
        signingConfigs {
            create("release") {
                storeFile = file(requireNotNull(assinatura.getProperty("storeFile")) { "keystore.properties sem storeFile" })
                storePassword = assinatura.getProperty("storePassword")
                keyAlias = assinatura.getProperty("keyAlias")
                keyPassword = assinatura.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (assinatura != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.coil-kt:coil-gif:2.7.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("androidx.work:work-runtime-ktx:2.10.3")
    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation(platform("com.google.firebase:firebase-bom:33.16.0"))
    implementation("com.google.firebase:firebase-messaging")

    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
