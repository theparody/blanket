# WebRTC'nin yerel kodu bu sınıfları adlarıyla çağırır; silinirse oda açılırken uygulama kapanır.
-keep class org.webrtc.** { *; }
-keep class org.jni_zero.** { *; }
-dontwarn org.webrtc.**
-dontwarn org.jni_zero.**
