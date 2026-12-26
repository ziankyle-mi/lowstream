# NewPipeExtractor & Rhino JS engine
-keep class org.mozilla.javascript.** { *; }
-keep class org.mozilla.classfile.ClassFileWriter
-keep class org.schabi.newpipe.extractor.services.youtube.** { *; }
-dontwarn org.mozilla.javascript.**
-dontwarn org.mozilla.classfile.**
-dontwarn javax.annotation.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn java.beans.**
-dontwarn javax.script.**
-dontwarn jdk.dynalink.**
-dontwarn org.jsoup.**
-dontwarn com.grack.nanojson.**

# Media3 ExoPlayer & MediaSession reflective builders
-keepclassmembers class * implements androidx.media3.exoplayer.source.MediaSource$Factory {
    public <init>(...);
}
-keepclassmembers class * implements androidx.media3.exoplayer.dash.DashChunkSource$Factory {
    public <init>(...);
}
-keepclassmembers class * implements androidx.media3.exoplayer.hls.HlsDataSourceFactory {
    public <init>(...);
}

# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
