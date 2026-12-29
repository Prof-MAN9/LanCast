# OkHttp optional platform classes
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Keep ZXing QR writer cleanly
-keep class com.google.zxing.qrcode.** { *; }

# Keep DataStore proto/preferences classes
-keepclassmembers class * extends androidx.datastore.preferences.protobuf.GeneratedMessageLite {
    <fields>;
}

# Keep foreground service entry point
-keep class com.example.service.ScreenCaptureService { *; }

# Keep WebRTC classes invoked from native libjingle
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
