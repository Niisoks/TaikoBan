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
# --- TaikoBan release rules (R8) ---

# OpenCV's native code finds its Java classes and methods by name, so none of them can be removed or renamed.
-keep class org.opencv.** { *; }

# Readable crash reports: line numbers stay, file names are hidden.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
