# AutoFit release keep rules (R8 full mode). Each block says WHY it exists.
# Everything else is covered by the default android-optimize rules and the libraries' own consumer rules.

# --- kotlinx.serialization ---
# AI DTOs (data/ai/dto), saved-routine JSON and the session-flex store are decoded by generated serializers.
# A renamed or removed serializer would turn a valid AI response into INVALID_RESPONSE at runtime.
-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisibleAnnotations, AnnotationDefault
-keep @kotlinx.serialization.Serializable class * { *; }
-keepclassmembers class **$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    public static ** Companion;
    public static ** INSTANCE;
    *** serializer(...);
}
-dontwarn kotlinx.serialization.**

# --- Room ---
# Entities, DAOs and the database are instantiated by generated code; migrations are looked up by version.
# Room's own consumer rules keep most of this, these lines are a safety net so the schema never drifts.
-keep class com.autofit.data.local.** { *; }
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# --- BuildConfig ---
# CLAUDE_API_KEY and DEBUG are read through it; DEBUG gates the AI diagnostics and the usage log.
-keep class com.autofit.BuildConfig { *; }

# --- Health Connect, OkHttp, Okio ---
# Optional platform classes that these libraries probe for; absence is handled by them.
-dontwarn androidx.health.connect.**
-dontwarn okhttp3.internal.platform.**
-dontwarn org.bouncycastle.**
-dontwarn org.conscrypt.**
-dontwarn org.openjsse.**
