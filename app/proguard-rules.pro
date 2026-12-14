# Keep JNI bridge and progress listener called from C++ (file_indexer.cpp)
-keep class com.devson.findev.FileIndexerNative {
    *;
}
-keep class com.devson.findev.FileIndexerNative$IndexProgressListener {
    void onProgress(int);
}

# Keep JSON and charset detection libraries
-keep class org.json.** { *; }
-keep class org.mozilla.universalchardet.** { *; }

# Ignore R8 missing annotation classes
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Remove verbose/debug logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
