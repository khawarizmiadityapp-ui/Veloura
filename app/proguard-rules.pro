# Veloura Release R8 / ProGuard Rules

# Preserve Gson serialized domain models & network DTOs
-keepattributes Signature, *Annotation*
-keep class com.glassroom.music.domain.model.** { *; }
-keep class com.glassroom.music.data.remote.dto.** { *; }
-keep class com.glassroom.music.data.local.PlaybackSessionSnapshot { *; }

# Keep Retrofit service interfaces
-keep interface com.glassroom.music.data.remote.MusicApiService { *; }

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**
