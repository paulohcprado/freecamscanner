# OpenCV Java bindings call into native code via JNI.
-keep class org.opencv.** { *; }
-dontwarn org.opencv.**

# Room entities
-keep class com.pcestari.freecamscanner.data.local.** { *; }
