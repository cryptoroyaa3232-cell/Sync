# Rename source file attribute to remove local file names from stack traces while preserving annotations & generics
-renamesourcefileattribute SourceFile
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,LineNumberTable

# Strip verbose, debug, and info logs in release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static boolean isLoggable(java.lang.String, int);
}

# Keep @Keep annotated classes and members (Firestore data models, etc.)
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

# Keep Firestore models annotated with @IgnoreExtraProperties for reflection deserialization
-keep @com.google.firebase.firestore.IgnoreExtraProperties class * { *; }

# Keep Room entities, DAOs, and generated database classes
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Keep Android manifest components (Services, DeviceAdmin, BroadcastReceivers, Widget, Tile, Shield Activity)
-keep public class com.example.enforcement.BlockShieldActivity { *; }
-keep public class com.example.enforcement.** extends android.app.Service { *; }
-keep public class com.example.enforcement.** extends android.app.admin.DeviceAdminReceiver { *; }
-keep public class com.example.enforcement.** extends android.content.BroadcastReceiver { *; }
-keep public class com.example.enforcement.** extends android.accessibilityservice.AccessibilityService { *; }
-keep public class com.example.widget.SharedTimeWidgetProvider { *; }
-keep public class com.example.widget.SharedTimeTileService { *; }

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
