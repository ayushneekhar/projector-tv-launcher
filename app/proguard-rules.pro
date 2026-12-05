# Keep line numbers and source file names for crash stack traces
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# kotlinx.serialization
-keep,includedescriptorclasses class com.neekhar.projectortvlauncher.**$$serializer { *; }
-keepclassmembers class com.neekhar.projectortvlauncher.** {
    *** Companion;
}
-keepclasseswithmembers class com.neekhar.projectortvlauncher.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# OkHttp & Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# Coil 3
-keep class coil3.** { *; }
-dontwarn coil3.**
