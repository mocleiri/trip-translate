package ca.rivulet.triptranslate.ui.utils

object LanguageUtils {

    val targetLanguages: List<Pair<String, String>> = listOf(
        "zh" to "Chinese",
        "ru" to "Russian",
    )

    val sourceLanguages: List<Pair<String, String>> = listOf(
        "en" to "English",
        "zh" to "Chinese",
        "ru" to "Russian",
    )

    private val allNames: Map<String, String> =
        (sourceLanguages + targetLanguages).toMap()

    fun displayName(code: String): String = allNames[code] ?: code.uppercase()

    fun speakLabel(code: String): String {
        return when {
            code.startsWith("zh", ignoreCase = true) -> "说话"
            code.startsWith("es", ignoreCase = true) -> "Hablar"
            code.startsWith("fr", ignoreCase = true) -> "Parler"
            code.startsWith("de", ignoreCase = true) -> "Sprechen"
            code.startsWith("ja", ignoreCase = true) -> "話す"
            code.startsWith("ko", ignoreCase = true) -> "말하기"
            code.startsWith("ru", ignoreCase = true) -> "Говорить"
            else -> "Speak"
        }
    }

    fun stopLabel(code: String): String {
        return when {
            code.startsWith("zh", ignoreCase = true) -> "停止"
            code.startsWith("es", ignoreCase = true) -> "Detener"
            code.startsWith("fr", ignoreCase = true) -> "Arrêter"
            code.startsWith("de", ignoreCase = true) -> "Stopp"
            code.startsWith("ja", ignoreCase = true) -> "停止"
            code.startsWith("ko", ignoreCase = true) -> "정지"
            code.startsWith("ru", ignoreCase = true) -> "Стоп"
            else -> "Stop"
        }
    }

    fun translatingLabel(code: String): String {
        return when {
            code.startsWith("zh", ignoreCase = true) -> "翻译中…"
            code.startsWith("ru", ignoreCase = true) -> "Перевод…"
            else -> "Translating…"
        }
    }

    fun promptLabel(code: String): String {
        return when {
            code.startsWith("zh", ignoreCase = true) -> "请按下方按钮说话…"
            code.startsWith("ru", ignoreCase = true) -> "Нажмите внизу, чтобы говорить…"
            else -> "Press below to speak…"
        }
    }
}
