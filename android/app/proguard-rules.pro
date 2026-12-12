-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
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
