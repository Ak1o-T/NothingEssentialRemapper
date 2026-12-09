-allowaccessmodification
-repackageclasses 'o'

-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# Keep AndroidManifest components
-keep public class * extends android.app.Activity
-keep public class * extends android.app.Service
-keep public class * extends android.content.BroadcastReceiver
-keep public class * extends android.content.ContentProvider
-keep public class * extends android.accessibilityservice.AccessibilityService

# Keep R class fields
-keepclassmembers class **.R$* {
    public static <fields>;
}

# Keep Shizuku API / AIDL / Provider
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-keep interface moe.shizuku.** { *; }

# Keep Parcelable / enum values()
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Suppress warnings for optional compile-time annotations and hidden Android APIs
-dontwarn kotlin.**
-dontwarn kotlinx.**
-dontwarn org.jetbrains.**
-dontwarn org.intellij.**
-dontwarn javax.**
-dontwarn rikka.shizuku.**
-dontwarn moe.shizuku.**
-dontwarn android.os.ServiceManager
