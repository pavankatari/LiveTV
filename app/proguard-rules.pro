# ProGuard rules for LiveTV

# Keep AndroidX / Media3
-keep class androidx.media3.** { *; }
-keep interface androidx.media3.** { *; }
-keep class androidx.media3.exoplayer.** { *; }
-keep class androidx.media3.ui.** { *; }

# Keep VLC / libvlc
-keep class org.videolan.libvlc.** { *; }
-keep class org.videolan.libvlc.util.** { *; }
-keep class org.videolan.medialibrary.** { *; }

# Keep Glide
-keep class com.bumptech.glide.** { *; }
-keep class com.bumptech.glide.integration.** { *; }
-keep public class * implements com.bumptech.glide.module.GlideModule
-keep public class * extends com.bumptech.glide.AppGlideModule
-keep public enum com.bumptech.glide.load.resource.gif.GifDrawable$GifDecoder

# Keep LiquidGlass
-keep class com.example.liquidglass.** { *; }

# Keep OkHttp
-keep class okhttp3.** { *; }
-keep interface okhttp3.** { *; }
-dontwarn okhttp3.**
-dontwarn okio.**

# Keep app model / data (reflection used)
-keep class com.livetv.app.model.** { *; }
-keep class com.livetv.app.data.** { *; }
-keep class com.livetv.app.util.UpdateChecker { *; }

# Keep Activities (declared in manifest)
-keep class com.livetv.app.** extends android.app.Activity { *; }

# Keep native methods
-keepclasseswithmembernames class * {
    native <methods>;
}

# Preserve method names for media3 callbacks
-keepnames class androidx.media3.common.Player$** { *; }

-dontnote android.**
-dontnote androidx.**
-dontwarn android.graphics.RuntimeColorFilter
-dontwarn android.graphics.RuntimeXfermode
-dontwarn androidx.media3.**
-dontwarn org.videolan.**
-dontwarn com.bumptech.glide.**
