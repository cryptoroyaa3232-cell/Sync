# Preserve line numbers and annotations for diagnostics & reflection
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,SourceFile,LineNumberTable

# Keep @Keep annotated classes and members (Firestore data models, etc.)
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Firestore models used with toObject() / serialization
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }
-keep class com.example.data.model.** { *; }

# Keep Room entities, DAOs, and generated database classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }
-keep class com.example.data.local.** { *; }

# Keep Android enforcement components (AccessibilityService, DeviceAdmin, BroadcastReceivers, Services)
-keep public class com.example.enforcement.** extends android.app.Service { *; }
-keep public class com.example.enforcement.** extends android.app.admin.DeviceAdminReceiver { *; }
-keep public class com.example.enforcement.** extends android.content.BroadcastReceiver { *; }
-keep public class com.example.enforcement.** extends android.accessibilityservice.AccessibilityService { *; }

# Firebase & Google Play Services / Credential Manager
-dontwarn com.google.firebase.**
-dontwarn com.google.android.gms.**
-keep class androidx.credentials.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
-dontwarn org.bouncycastle.**

# CameraX & ZXing QR scanner
-keep class androidx.camera.** { *; }
-keep class com.google.zxing.** { *; }

# Coroutines
-dontwarn kotlinx.coroutines.**
