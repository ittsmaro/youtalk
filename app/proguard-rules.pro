# Keep YouTalk data/DTO models and error classes readable so obfuscated prefixes never leak into UI errors.
-keepattributes *Annotation*,Signature,SourceFile,LineNumberTable
-keep class com.maro.youtalk.data.** { *; }
-keep class com.maro.youtalk.network.** { *; }
-keep class com.maro.youtalk.audio.** { *; }

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# org.json
-keep class org.json.** { *; }

# Tink / EncryptedSharedPreferences
-keep class com.google.crypto.tink.** { *; }
