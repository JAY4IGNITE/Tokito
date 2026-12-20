# Tokito release R8 / ProGuard keep rules.

# MediaPipe GenAI / LiteRT / TFLite use JNI and reflection on their own classes.
-keep class com.google.mediapipe.** { *; }
-keep class com.google.protobuf.** { *; }
-keep class org.tensorflow.lite.** { *; }
-keep class com.cactus.** { *; }
-keep class com.teamtokito.tokito.cactus.** { *; }
-dontwarn com.google.mediapipe.**
-dontwarn com.google.protobuf.**
-dontwarn org.tensorflow.lite.**
-dontwarn com.cactus.**

# ML Kit, CameraX, ZXing, and Tink crypto
-keep class com.google.mlkit.** { *; }
-keep class com.google.crypto.tink.** { *; }
-keep class androidx.camera.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.crypto.tink.**

# Room entities/DAOs are accessed by generated code; keep field names for @Entity classes.
-keep class com.teamtokito.tokito.db.entities.** { *; }
-keep class com.teamtokito.tokito.db.CapturedEvent { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { *; }

# Services, activities, and receivers referenced from the manifest
-keep class com.teamtokito.tokito.services.** extends android.app.Service { *; }
-keep class com.teamtokito.tokito.automation.ReminderReceiver { *; }
-keep class com.teamtokito.tokito.automation.BootReceiver { *; }
-keep class com.teamtokito.tokito.security.LinkGuardActivity { *; }
-keep class com.teamtokito.tokito.security.ScanGuardActivity { *; }
-keep class com.teamtokito.tokito.security.ScanGuardTileService { *; }
-keep class com.teamtokito.tokito.security.ScanGuardWidgetProvider { *; }
-keep class com.teamtokito.tokito.TokitoWidgetProvider { *; }
-keep class com.teamtokito.tokito.email.EmailOAuthRedirectActivity { *; }
-keep class com.teamtokito.tokito.services.AutofillUnlockActivity { *; }

# Kotlin coroutines
-dontwarn kotlinx.coroutines.**

# SQLCipher: native library calls back into these classes by name.
-keep class net.zetetic.database.** { *; }
-dontwarn net.zetetic.database.**

# LiteRT-LM loads its classes from native code by name.
-keep class com.google.ai.edge.litertlm.** { *; }
-dontwarn com.google.ai.edge.litertlm.**

# libsodium (lazysodium) calls into JNA by reflection.
-keep class com.sun.jna.** { *; }
-keep class com.goterl.lazysodium.** { *; }
-dontwarn java.awt.**

# Release builds keep no debug, verbose or info logging: nothing about a message, link or person is written to the device log.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# sherpa-onnx (voice mode): its native code reads these classes' fields by name, so R8 must not rename or drop them.
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**
# The TTS audio callback is invoked from native code as invoke([F)Ljava/lang/Integer; by name; without this R8 renames the class and drops that method, and voice mode aborts after the first reply.
-keep class com.teamtokito.tokito.voice.NeuralTts$* { *; }
