# Keep Gson generic signatures and @SerializedName fields/classes
-keepattributes Signature
-keepattributes *Annotation*
-keepclassmembers,allowobfuscation class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Keep app data models serialized by Gson (including enum constants)
-keep class com.jim.sharetocomputer.ShareInfo { *; }
-keep class com.jim.sharetocomputer.FileInfo { *; }
-keep class com.jim.sharetocomputer.QrCodeInfo { *; }
-keep class com.jim.sharetocomputer.data.ShareItemType { *; }
-keep class com.jim.sharetocomputer.data.ShareItemDto { *; }
-keep class com.jim.sharetocomputer.data.ShareItemsResponse { *; }

# Keep NanoHTTPD internals
-keep class fi.iki.elonen.** { *; }

# Suppress harmless missing-class warnings from optional/JVM-only dependencies
-dontwarn java.lang.instrument.**
