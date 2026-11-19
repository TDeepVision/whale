# whale is open source (GPL-3.0), so names are kept: readable crash reports matter more than hiding them.
# Obfuscation also broke the yt-dlp library, which creates classes by reflection ("class fj is not a
# concrete class" in release builds). Shrinking and optimization stay on.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable

# youtubedl-android and the Jackson / commons-compress code it uses reflectively.
-keep class com.yausername.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keep class org.apache.commons.compress.archivers.zip.** { *; }
-dontwarn com.fasterxml.jackson.databind.**
-dontwarn org.apache.commons.compress.**
-dontwarn javax.lang.model.element.Modifier

# kotlinx.serialization is covered by the plugin's consumer rules; Room, Hilt, Coil and OkHttp ship their own.

# Rust core: UniFFI's generated bindings (com.whale.rust) call the native library through JNA, which
# finds classes, fields and callbacks by reflection, so R8 must keep both packages whole.
-keep class com.sun.jna.** { *; }
-keep class * implements com.sun.jna.** { *; }
-keep class com.whale.rust.** { *; }
-dontwarn java.awt.**
