package com.example.instantvoicetranslate.ui.utils

object LanguageUtils {

    val sourceLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "zh" to "Chinese",
    )

    private val allNames: Map<String, String> =
        sourceLanguages.toMap()

    fun displayName(code: String): String = allNames[code] ?: code.uppercase()
}
