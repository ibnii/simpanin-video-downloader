# The source is public, so names stay readable in crash logs. Only unused code is removed.
-dontobfuscate

# Starts Python and FFmpeg, and reads the yt-dlp release info through Jackson.
-keep class com.yausername.** { *; }

# Creates its zip extra field handlers by reflection while unpacking Python and FFmpeg.
-keep class * implements org.apache.commons.compress.archivers.zip.ZipExtraField { <init>(); }

# commons-compress can also read zip entries packed with these optional libraries. The ones in the APK are not.
-dontwarn com.github.luben.zstd.**
-dontwarn org.tukaani.xz.**
