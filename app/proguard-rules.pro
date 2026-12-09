# DWIX Camera ProGuard / R8 Rules
-keepattributes Signature,InnerClasses,EnclosingMethod
-keepattributes *Annotation*

-keepclassmembers class kotlinx.serialization.json.** { *; }
-keep,includedescriptorclasses class com.dwixlabs.camera.core.network.protocol.**$$serializer { *; }
-keepclassmembers class com.dwixlabs.camera.core.network.protocol.** {
    *** Companion;
}

-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Exceptions
-keepclasseswithmembers class * {
    @retrofit2.http.* <methods>;
}

-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**

-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
