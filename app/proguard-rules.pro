# Vosk calls its native engine through JNA, which finds classes and methods by name.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class org.vosk.** { *; }
-dontwarn java.awt.**
# sherpa-onnx's native library finds its Kotlin classes, fields and methods by name.
-keep class com.k2fsa.sherpa.onnx.** { *; }
