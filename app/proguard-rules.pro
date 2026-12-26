# ---- kotlinx.serialization ----
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-dontnote kotlinx.serialization.**
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.youtalk.app.**$$serializer { *; }
-keepclassmembers class com.youtalk.app.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.youtalk.app.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.youtalk.app.network.** { *; }
-keep class com.youtalk.app.data.local.** { *; }

# ---- OkHttp / Okio ----
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepclassmembers class okhttp3.internal.ws.** { *; }

# ---- Coroutines ----
-dontwarn kotlinx.coroutines.**
-keepclassmembers class kotlinx.coroutines.** { volatile <fields>; }

# ---- kotlinx.serialization: explicit keeps for R8 full mode ----
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault,Signature,InnerClasses,EnclosingMethod
-keep @kotlinx.serialization.Serializable class com.youtalk.app.** { *; }
-keep class com.youtalk.app.network.**$$serializer { *; }
-keep class com.youtalk.app.data.**$$serializer { *; }
-keepclassmembers class com.youtalk.app.network.** { *** Companion; }
-keepclassmembers class com.youtalk.app.data.** { *** Companion; }
-keepclasseswithmembers class com.youtalk.app.network.** { kotlinx.serialization.KSerializer serializer(...); }
-keepclasseswithmembers class com.youtalk.app.data.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class kotlinx.serialization.json.** { *; }
-keep class kotlinx.serialization.internal.** { *; }
-dontwarn kotlinx.serialization.**

# ---- Room ----
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-keep class androidx.room.RoomDatabase { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class * implements androidx.room.Dao { *; }
-keep class androidx.room.Room_Impl { *; }
-keep class *_Impl { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase { <init>(); }
-dontwarn androidx.room.paging.**

# ---- Compose keeps tooling quiet ----
-dontwarn androidx.compose.**
