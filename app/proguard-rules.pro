# Add project specific ProGuard rules here.

# Ktor — keep all Ktor internals
-keep class io.ktor.** { *; }
-keepclassmembers class io.ktor.** { *; }

# Netty
-keep class io.netty.** { *; }
-dontwarn io.netty.**

# ZXing
-keep class com.google.zxing.** { *; }

# Kotlin coroutines
-keepclassmembernames class kotlinx.** {
    volatile <fields>;
}

# Kotlin serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
