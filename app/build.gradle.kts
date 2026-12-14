import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// Secrets live in local.properties (git-ignored), never in source.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// The one place the version lives: tokito.versionName in gradle.properties, as MAJOR.MINOR.PATCH.
// versionCode is derived from it so every release is strictly greater than the last, and the
// release workflow refuses a tag that doesn't match it.
val tokitoVersionName: String = providers.gradleProperty("tokito.versionName").get()
val tokitoVersionCode: Int = run {
    val parts = Regex("""^(\d+)\.(\d+)\.(\d+)$""").matchEntire(tokitoVersionName)?.groupValues?.drop(1)?.map(String::toInt)
        ?: error("tokito.versionName must be MAJOR.MINOR.PATCH, got '$tokitoVersionName'")
    val (major, minor, patch) = parts
    require(minor < 100 && patch < 100) { "minor and patch must stay below 100" }
    major * 10_000 + minor * 100 + patch
}

// Release signing key, from local.properties (or written there by CI). Absent on machines
// without the key: release builds then come out unsigned and debug builds use the debug key.
val releaseKeystore: File? = localProperties.getProperty("RELEASE_STORE_FILE")
    ?.let { rootProject.file(it) }
    ?.takeIf { it.exists() }

android {
    namespace = "com.teamtokito.tokito"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.teamtokito.tokito"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        minSdk = 26
        targetSdk = 36
        versionCode = tokitoVersionCode
        versionName = tokitoVersionName

        // Google Safe Browsing key, restricted in Cloud Console to this package + signing SHA-1.
        // Blank when absent: LinkGuard then checks links on the device only.
        buildConfigField(
            "String",
            "SAFE_BROWSING_API_KEY",
            "\"${localProperties.getProperty("SAFE_BROWSING_API_KEY", "")}\""
        )

        // Backend (encrypted backups) and HF Token. Read from
        // local.properties so no project config is committed; blank means "not set up".
        fun local(key: String, default: String = "") =
            "\"${localProperties.getProperty(key, default)}\""
        buildConfigField("String", "BACKEND_URL", local("BACKEND_URL"))
        for (key in listOf(
            "FIREBASE_APP_ID",
            "FIREBASE_PROJECT_ID",
            "FIREBASE_API_KEY",
            "GOOGLE_WEB_CLIENT_ID",
            "GOOGLE_OAUTH_CLIENT_ID",
            "MICROSOFT_OAUTH_CLIENT_ID"
        )) {
            buildConfigField("String", key, local(key))
        }
        buildConfigField("String", "HF_TOKEN", local("HF_TOKEN"))
    }

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = localProperties.getProperty("RELEASE_STORE_PASSWORD")
                keyAlias = localProperties.getProperty("RELEASE_KEY_ALIAS")
                keyPassword = localProperties.getProperty("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // Debug builds are signed with the release key too when it's present, so the phone, the
        // Firebase SHA fingerprints and the Safe Browsing key restriction all see one certificate.
        debug {
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources {
        noCompress += listOf("tflite", "bin")
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("com.google.firebase:firebase-auth:23.2.0")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.ui:ui-text-google-fonts")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Security: hardware-backed encryption (Tink + Android Keystore) and the biometric app lock
    implementation("com.google.crypto.tink:tink-android:1.23.0")
    implementation("androidx.biometric:biometric:1.1.0")

    // Personal documents & Live Vision: on-device document scanner, OCR, image labeling & QR decode
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.zxing:core:3.5.3")

    // CameraX for Live Camera Vision Mode
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Backdrop blur for the three glass surfaces (nav bar, tab bar, voice overlay)
    implementation("dev.chrisbanes.haze:haze:1.7.3")

    // Navigation Compose
    implementation("androidx.navigation:navigation-compose:2.10.1")

    // Room
    val roomVersion = "2.8.5"
    implementation("androidx.room:room-runtime:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.11.2")

    // MediaPipe LLM Inference.
    implementation("com.google.mediapipe:tasks-genai:0.10.20")

    // On-Device Pre-Inference Firewall & Guardrail
    implementation("org.tensorflow:tensorflow-lite:2.16.1")

    // Unit tests (app/src/test)
    testImplementation("junit:junit:4.13.2")
}
