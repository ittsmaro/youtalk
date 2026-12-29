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

# Tink (pulled in by androidx.security:security-crypto) references optional
# compile-only libraries that are not on the runtime classpath. R8 only needs
# to be told they are absent; none of them is used by this app.
-dontwarn com.google.api.client.http.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.joda.time.**
