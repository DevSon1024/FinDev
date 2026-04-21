# Add project specific ProGuard rules here.
-keep class fi.iki.elonen.** { *; }
-keep class org.json.** { *; }

# Keep application classes
-keep class com.exiahuang.filehub.** { *; }

# Encrypt strings that might contain credentials
-obfuscationdictionary obfuscation_dic.txt
-classobfuscationdictionary obfuscation_dic.txt

# Ignore R8 missing classes
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**

# Remove logging in release
-assumenosideeffects class android.util.Log {
    public static *** d(...);
    public static *** v(...);
    public static *** i(...);
}
