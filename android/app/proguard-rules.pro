-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep class com.lena.study.ui.components.LenaNativeBridge { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.lena.study.core.**$$serializer { *; }
-keepclassmembers class com.lena.study.core.** {
    *** Companion;
}
-keepclasseswithmembers class com.lena.study.core.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.lena.study.core.ReminderWorker { *; }
-keep class com.lena.study.widget.LenaWidgetProvider { *; }

# Sherpa-ONNX JNI callbacks and config structs must never be obfuscated
-keep class com.k2fsa.sherpa.onnx.** { *; }
-dontwarn com.k2fsa.sherpa.onnx.**

# Apache Commons Compress optional codecs (only BZip2 + Tar are used)
-dontwarn org.apache.commons.compress.**
-dontwarn org.apache.commons.io.**
-dontwarn org.tukaani.**
-dontwarn com.github.luben.**
-dontwarn org.brotli.**
-dontwarn javax.naming.**

# Strip verbose/debug/info logs from release builds
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
