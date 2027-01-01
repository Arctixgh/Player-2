# PrismPlay Release R8 / ProGuard Configuration
# Preserves debugging line numbers for crash diagnostics while keeping shrinking aggressive.

-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# ---------------------------------------------------------------------------
# App entry points & Android Manifest components
# ---------------------------------------------------------------------------
-keep public class com.prismplay.MainActivity {
    public <init>();
}
-keep public class com.prismplay.player.PrismPlaybackService {
    public <init>();
}
-keep public class com.prismplay.updater.AppUpdateBackgroundJobService {
    public <init>();
}
-keep public class com.prismplay.updater.AppUpdateBootReceiver {
    public <init>();
}

# ---------------------------------------------------------------------------
# Google Cast SDK (referenced via AndroidManifest <meta-data>)
# ---------------------------------------------------------------------------
-keep public class com.prismplay.cast.PrismCastOptionsProvider {
    public <init>();
    public com.google.android.gms.cast.framework.CastOptions getCastOptions(android.content.Context);
    public java.util.List getAdditionalSessionProviders(android.content.Context);
}

# ---------------------------------------------------------------------------
# Media3 / ExoPlayer & Jellyfin FFmpeg native decoder
# ---------------------------------------------------------------------------
-keepclassmembers class androidx.media3.exoplayer.hls.HlsMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclassmembers class androidx.media3.exoplayer.dash.DashMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}
-keepclassmembers class androidx.media3.exoplayer.rtsp.RtspMediaSource$Factory {
    public <init>();
}
-keepclassmembers class androidx.media3.exoplayer.smoothstreaming.SsMediaSource$Factory {
    public <init>(androidx.media3.datasource.DataSource$Factory);
}

-keep class androidx.media3.decoder.ffmpeg.FfmpegLibrary {
    public static boolean isAvailable();
    public static java.lang.String getVersion();
    public static boolean supportsFormat(java.lang.String);
}
-keep class androidx.media3.decoder.ffmpeg.FfmpegAudioRenderer {
    public <init>(...);
}
-keepclasseswithmembernames class * {
    native <methods>;
}

# ---------------------------------------------------------------------------
# OkHttp / Optional JVM annotations
# ---------------------------------------------------------------------------
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.*
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
