# JNI bindings for llama.cpp native engine
-keepclassmembers class com.example.instantvoicetranslate.translation.LlamaCppEngine* {
    native <methods>;
    *;
}
-keep class com.example.instantvoicetranslate.translation.LlamaCppEngine$TokenCallback { *; }

# Room Database entities
-keep class com.example.instantvoicetranslate.data.history.TranslationHistoryEntry { *; }

# ML Kit GenAI speech recognition & vision
-keep class com.google.mlkit.** { *; }

