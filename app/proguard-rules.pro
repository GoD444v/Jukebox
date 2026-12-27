# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# If your project uses WebView with JS, uncomment the following
# and specify the fully qualified class name to the JavaScript interface
# class:
#-keepclassmembers class fqcn.of.javascript.interface.for.webview {
#   public *;
#}

# Uncomment this to preserve the line number information for
# debugging stack traces.
#-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile
# --- Jukebox release keeps (2.5.0, minification on) ---
# kotlinx.serialization: generated serializers are looked up reflectively,
# innertubex models included.
-keepattributes Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable
-if class * {
    @kotlinx.serialization.Serializable class *;
}
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
    @kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    kotlin.Metadata <fields>;
}
# Companion objects are reached reflectively by generated serializers.
-keepclassmembers class * {
    public static final * Companion;
}
# innertubex + ktor: engines/models are resolved reflectively.
-keep class com.metrolist.innertubex.models.** { *; }
-keepclassmembers class io.ktor.client.engine.okhttp.** { *; }
# ffmpeg-kit JNI entry points are looked up by name from native code.
-keep class com.arthenica.ffmpegkit.** { *; }
# Room-generated implementations (kept by the library rules too; belt and braces).
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class **_Impl { *; }
# kuromoji loads its dictionary by relative classpath resource
# (doubleArrayTrie.bin next to its classes); renaming the package breaks the
# lookup and crashes Japanese romanization in release builds. Echo keeps it too.
-keep class com.atilika.kuromoji.** { *; }
# PoToken WebView bridge: JS calls these methods by name from po_token.html;
# renamed methods silently break token minting in release builds (Echo keeps
# its JavascriptInterface members the same way).
-keepclassmembers class jukebox.music.data.potoken.** {
    @android.webkit.JavascriptInterface <methods>;
}
