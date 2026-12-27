# =========================================================================
# Zenith CashFlow - Production ProGuard & R8 Optimization Rules
# =========================================================================

# --- General Optimization & Stack Trace Preservation ---
-keepattributes SourceFile,LineNumberTable
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# --- AndroidX & Jetpack Compose ---
-dontwarn androidx.**
-keep class androidx.compose.** { *; }
-keep class androidx.lifecycle.** { *; }
-keep class androidx.navigation.** { *; }
-keep class androidx.biometric.** { *; }
-dontwarn androidx.biometric.**

# --- Java Cryptography / Android Keystore ---
-keep class java.security.** { *; }
-keep class javax.crypto.** { *; }

# --- Strip Verbose/Debug Logs in Release Builds ---
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# --- Kotlin Coroutines ---
-keepnames class kotlinx.coroutines.internal.MainDispatcherFactory {}
-keepnames class kotlinx.coroutines.CoroutineExceptionHandler {}
-keepclassmembers class kotlinx.coroutines.** {
    volatile <fields>;
}

# --- Kotlinx Serialization ---
-dontnote kotlinx.serialization.SerializationKt
-dontwarn kotlinx.atomicfu.**
-dontwarn org.slf4j.**
-dontwarn java.lang.invoke.**
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keepclassmembers class **$$serializer {
    *;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
-keepclasseswithmembers class * {
    @kotlinx.serialization.Serializable <init>(...);
}

# --- Supabase & Ktor Client ---
-keep class io.github.jan.supabase.** { *; }
-keep interface io.github.jan.supabase.** { *; }
-keep class io.ktor.** { *; }
-keep interface io.ktor.** { *; }
-dontwarn io.ktor.**

# --- Room Database ---
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**
-keepclassmembers class * extends androidx.room.RoomDatabase {
    <init>();
}

# --- Domain, Sync DTOs, ViewModel & Components ---
-keep class com.zenith.app.domain.** { *; }
-keep class com.zenith.app.data.models.** { *; }
-keep class com.zenith.app.data.network.** { *; }
-keep class com.zenith.app.data.repository.** { *; }
-keep class com.zenith.app.data.export.** { *; }
-keep class com.zenith.app.data.notifications.** { *; }
-keep class com.zenith.app.data.util.** { *; }
-keep class com.zenith.app.data.ai.** { *; }
-keep class com.zenith.app.data.update.** { *; }
-keep class com.zenith.app.data.upi.** { *; }
-keep class com.zenith.app.widget.** { *; }
-keep class com.zenith.app.ui.viewmodel.** { *; }
-keep class com.zenith.app.BuildConfig { *; }

# --- Google ML Kit ---
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.vision.** { *; }
-dontwarn com.google.mlkit.**

# --- Credential Manager & Google Sign-In ---
-keep class androidx.credentials.** { *; }
-keep class com.google.android.libraries.identity.googleid.** { *; }
-keep class androidx.browser.** { *; }
-keep class com.google.android.gms.auth.** { *; }
-keep class com.google.android.gms.common.** { *; }
-dontwarn androidx.credentials.**
-dontwarn com.google.android.libraries.identity.googleid.**

# --- CameraX ---
-dontwarn androidx.camera.**
-keep class androidx.camera.** { *; }
