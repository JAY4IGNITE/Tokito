import java.net.URL
import java.security.MessageDigest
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

// Supabase and Google keys may also sit in the git-ignored .env; local.properties wins.
val dotEnv = Properties().apply {
    val file = rootProject.file(".env")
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

        // Supabase and Google sign-in keys. Read from
        // local.properties or .env so no project config is committed; blank means "not set up".
        fun local(key: String): String {
            val value = listOf(localProperties, dotEnv).map { it.getProperty(key).orEmpty().trim().trim('"', '\'') }
                .firstOrNull { it.isNotEmpty() }.orEmpty()
            return "\"$value\""
        }
        for (key in listOf(
            "SUPABASE_URL",
            "SUPABASE_PUBLISHABLE_KEY",
            "GOOGLE_WEB_CLIENT_ID",
            "GOOGLE_OAUTH_CLIENT_ID"
        )) {
            buildConfigField("String", key, local(key))
        }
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
            // Phones are arm; x86 and x86_64 only add about 146 MB for emulators. Debug builds keep all four.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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
        noCompress += listOf("tflite", "bin", "onnx")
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
    // Encryption at rest for the Room database (see db/DbEncryption.kt). 16 KB page-size aligned.
    implementation("net.zetetic:sqlcipher-android:4.6.1@aar")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.11.2")

    // MediaPipe LLM Inference.
    // On-device language model runtime (Qwen 3.5 ships as a .litertlm file).
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")

    // On-Device Pre-Inference Firewall & Guardrail
    // The guard model uses the org.tensorflow.lite API, which LiteRT (pulled in by the line above) already provides;
    // a separate TensorFlow Lite dependency would duplicate those classes.

    // Unit tests (app/src/test)
    // Offline speech engine for the Piper neural voices (Voice mode). Fetch with scripts/fetch-voices.sh.
    implementation(mapOf("name" to "sherpa-onnx-1.12.23", "ext" to "aar"))
    // libsodium for the laptop sync (same primitives as the agent). The JVM unit tests use the desktop build of it.
    implementation("com.goterl:lazysodium-android:5.1.0@aar")
    implementation("net.java.dev.jna:jna:5.14.0@aar")
    testImplementation("com.goterl:lazysodium-java:5.1.4")
    testImplementation("net.java.dev.jna:jna:5.14.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}

// ---- The language model ships inside the APK -------------------------------------------------------
// Qwen 3.5 0.8B (mixed 4/8-bit). The 464 MiB file is not in git: it is fetched once into src/main/assets
// (resumable by re-running), checked against the publisher's SHA-256, and packed into every build, where
// the APK's own compression packs it as is. Skip with -PskipModel for UI-only work; the app
// then runs in Instant Mode.
val bundledModel = layout.projectDirectory.file("src/main/assets/models/qwen3.5-0.8b-mixed48.litertlm").asFile
val bundledModelBytes = 486_539_264L
val bundledModelSha256 = "61c65dbcaa86461184df1b60a82941c5d3e65fb535411d1b2192ccf222e98b35"
val bundledModelUrl = "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/main/" +
    "Qwen3.5-0.8B_mixed48_h1024.litertlm"

val fetchModel by tasks.registering {
    group = "tokito"
    description = "Downloads the bundled language model into src/main/assets if it is missing."
    outputs.file(bundledModel)
    onlyIf { !project.hasProperty("skipModel") && (!bundledModel.exists() || bundledModel.length() != bundledModelBytes) }
    doLast {
        bundledModel.parentFile.mkdirs()
        val partial = File(bundledModel.path + ".partial").apply { delete() }
        logger.lifecycle("Downloading the language model (464 MiB)...")
        URL(bundledModelUrl).openStream().use { input -> partial.outputStream().use { input.copyTo(it, 1 shl 20) } }
        val digest = MessageDigest.getInstance("SHA-256")
        partial.inputStream().use { s -> val buf = ByteArray(1 shl 20); while (true) { val n = s.read(buf); if (n < 0) break; digest.update(buf, 0, n) } }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        if (actual != bundledModelSha256) {
            partial.delete()
            throw GradleException("The downloaded model failed its checksum ($actual). Run the build again.")
        }
        check(partial.renameTo(bundledModel)) { "Could not move the model into place" }
    }
}
tasks.matching { it.name == "preBuild" }.configureEach { dependsOn(fetchModel) }
