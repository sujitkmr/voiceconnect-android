# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers @kotlinx.serialization.Serializable class ** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.voiceconnect.**$$serializer { *; }
# Retrofit service interfaces
-keep,allowobfuscation interface com.voiceconnect.app.data.remote.ApiService
-keepattributes Signature, Exceptions
# Agora voice SDK (JNI callbacks)
-keep class io.agora.** { *; }
-dontwarn io.agora.**
