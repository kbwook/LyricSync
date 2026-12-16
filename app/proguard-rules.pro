# Proguard rules for LyricSync
-keep class com.lyricsync.player.data.remote.** { *; }
-keep class com.lyricsync.player.data.model.** { *; }
-keep class com.lyricsync.player.data.db.** { *; }
-keep class org.jaudiotagger.** { *; }
-dontwarn org.jaudiotagger.**
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn javax.swing.**
