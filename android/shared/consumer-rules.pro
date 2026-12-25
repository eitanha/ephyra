# The bindings of the core are called by name, from JNA
-keep class com.sun.jna.** { *; }
-keep class * extends com.sun.jna.Structure { *; }
-keep interface * extends com.sun.jna.Callback { *; }
-keep class * implements com.sun.jna.Callback { *; }
-dontwarn java.awt.**

# Rust calls this one by name, to ask Android about a certificate
-keep, includedescriptorclasses class org.rustls.platformverifier.** { *; }

# libass-android reads these two by name, to get the styled subtitles of an MKV
-keep class androidx.media3.extractor.mkv.MatroskaExtractor {
    androidx.media3.extractor.ExtractorOutput extractorOutput;
    androidx.media3.common.util.ParsableByteArray subtitleSample;
}
