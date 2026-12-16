# Proguard rules for LyricSync
-keep class com.lyricsync.player.data.remote.** { *; }
-keep class com.lyricsync.player.data.model.** { *; }
-keep class com.lyricsync.player.data.db.** { *; }
-keep class org.jaudiotagger.** { *; }
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
