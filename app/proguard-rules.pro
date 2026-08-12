# JNI bindings for llama.cpp native engine
-keepclassmembers class ca.rivulet.triptranslate.translation.LlamaCppEngine* {
    native <methods>;
    *;
}
-keep class ca.rivulet.triptranslate.translation.LlamaCppEngine$TokenCallback { *; }

# Room Database entities
-keep class ca.rivulet.triptranslate.data.history.TranslationHistoryEntry { *; }

# ML Kit GenAI speech recognition & vision
-keep class com.google.mlkit.** { *; }

