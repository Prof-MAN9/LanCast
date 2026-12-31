# OkHttp optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Preserve reflection, generics, annotations, and enums used by Jackson & libraries
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions
-keepclassmembers class * extends java.lang.Enum {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Keep ZXing QR writer cleanly
-keep class com.google.zxing.qrcode.** { *; }

# Keep DataStore proto/preferences classes
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Keep foreground service entry point
-keep class com.example.service.ScreenCaptureService { *; }

# Keep WebRTC classes invoked from native libjingle and reflection playback capture
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-keep class com.example.webrtc.** { *; }

# Keep embedded yt-dlp wrapper, common helpers, Apache Commons, Jackson & py4j cleanly
# (Prevents R8 NoClassDefFoundError/obfuscated failures like "Init failed: v90" in release builds)
-keep class com.yausername.** { *; }
-dontwarn com.yausername.**
-keep class org.apache.commons.compress.** { *; }
-dontwarn org.apache.commons.compress.**
-keep class org.apache.commons.io.** { *; }
-dontwarn org.apache.commons.io.**
-keep class com.fasterxml.jackson.** { *; }
-dontwarn com.fasterxml.jackson.**
-keepclassmembers @com.fasterxml.jackson.databind.annotation.JsonDeserialize class * { *; }
-keep class py4j.** { *; }
-dontwarn py4j.**
-dontwarn org.tukaani.xz.**
-dontwarn javax.xml.**
