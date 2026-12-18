# Keep SystemProperties reflection and OkHttp/Kotlin metadata clean
-dontwarn android.os.SystemProperties
-dontwarn okhttp3.**
-dontwarn okio.**
-keep class io.github.leonfox28.hyperosfcmguard.data.** { *; }
