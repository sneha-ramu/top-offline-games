# R8 rules for the qa build (and a future shrunk release build).
# The libraries bring their own rules (Compose, coroutines, kotlinx.serialization, Play review); these add the app's own.

# Saves and settings are kotlinx.serialization JSON. Games look their serializer up with serializer<T>(), which on Android
# finds it through the class's Companion by reflection, so keep every app serializer, companion and serializable object.
-keepattributes *Annotation*, InnerClasses, Signature, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault
-keep,includedescriptorclasses class com.topgames.**$$serializer { *; }
-keepclassmembers @kotlinx.serialization.Serializable class com.topgames.** {
    static ** Companion;
    public static ** INSTANCE;
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class com.topgames.**$Companion {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclasseswithmembers class com.topgames.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Enums are saved by name (Enum.name is kept by R8 anyway; this keeps valueOf/values for any lookup by name).
-keepclassmembers enum com.topgames.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# The native physics engine (when the NDK is installed) is found by JNI names.
-keepclasseswithmembernames,includedescriptorclasses class com.topgames.** {
    native <methods>;
}

# Compose resources (word lists, sounds) are read from assets through this provider.
-keep class org.jetbrains.compose.resources.AndroidContextProvider { *; }

# Stack traces in crash reports stay readable with the mapping file in build/outputs/mapping/qa.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

-dontwarn kotlinx.serialization.internal.ClassValueReferences
-dontwarn org.jetbrains.skia.**
-dontwarn org.jetbrains.skiko.**
