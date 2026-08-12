package ca.rivulet.triptranslate

import ca.rivulet.triptranslate.data.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Tests verifying AppSettings default values and language code handling.
 */
class AppSettingsTest {

    @Test
    fun `default source language is EN`() {
        val settings = AppSettings()
        assertEquals("en", settings.sourceLanguage)
    }

    @Test
    fun `default target language is ZH`() {
        val settings = AppSettings()
        assertEquals("zh", settings.targetLanguage)
    }

    @Test
    fun `custom source language is preserved`() {
        val settings = AppSettings(sourceLanguage = "ja")
        assertEquals("ja", settings.sourceLanguage)
    }

    @Test
    fun `custom target language is preserved`() {
        val settings = AppSettings(targetLanguage = "fr")
        assertEquals("fr", settings.targetLanguage)
    }

    @Test
    fun `source and target can be different non-default languages`() {
        val settings = AppSettings(sourceLanguage = "zh", targetLanguage = "ko")
        assertEquals("zh", settings.sourceLanguage)
        assertEquals("ko", settings.targetLanguage)
    }

    @Test
    fun `source and target languages are independent`() {
        val settings = AppSettings(sourceLanguage = "es", targetLanguage = "de")
        assertNotEquals(settings.sourceLanguage, settings.targetLanguage)
        assertEquals("es", settings.sourceLanguage)
        assertEquals("de", settings.targetLanguage)
    }

    @Test
    fun `all supported language codes are valid ISO 639-1`() {
        val supportedLanguages = listOf("en", "ru", "es", "de", "fr", "zh", "ja", "ko")
        supportedLanguages.forEach { code ->
            assertEquals(
                "Language code '$code' should be 2 characters",
                2,
                code.length
            )
        }
    }

    @Test
    fun `changing only source language preserves target language`() {
        val original = AppSettings(sourceLanguage = "en", targetLanguage = "ru")
        val modified = original.copy(sourceLanguage = "de")
        assertEquals("de", modified.sourceLanguage)
        assertEquals("ru", modified.targetLanguage)
    }

    @Test
    fun `changing only target language preserves source language`() {
        val original = AppSettings(sourceLanguage = "en", targetLanguage = "ru")
        val modified = original.copy(targetLanguage = "ja")
        assertEquals("en", modified.sourceLanguage)
        assertEquals("ja", modified.targetLanguage)
    }

    @Test
    fun `default ttsVoice is empty and custom value is preserved`() {
        val settings = AppSettings()
        assertEquals("", settings.ttsVoice)
        val custom = settings.copy(ttsVoice = "zh-cn-x-cce-local")
        assertEquals("zh-cn-x-cce-local", custom.ttsVoice)
    }

    @Test
    fun `default per-language voices are empty and custom values are preserved`() {
        val settings = AppSettings()
        assertEquals("", settings.ttsVoiceEn)
        assertEquals("", settings.ttsVoiceZh)

        val custom = settings.copy(
            ttsVoiceEn = "en-us-x-sfg-local",
            ttsVoiceZh = "cmn-cn-x-ccc-local"
        )
        assertEquals("en-us-x-sfg-local", custom.ttsVoiceEn)
        assertEquals("cmn-cn-x-ccc-local", custom.ttsVoiceZh)
    }

    @Test
    fun `ttsVoiceFor returns corresponding language voice`() {
        val settings = AppSettings(
            ttsVoiceEn = "en-us-voice-1",
            ttsVoiceZh = "zh-cn-voice-2"
        )
        assertEquals("en-us-voice-1", settings.ttsVoiceFor("en"))
        assertEquals("en-us-voice-1", settings.ttsVoiceFor("en-US"))
        assertEquals("zh-cn-voice-2", settings.ttsVoiceFor("zh"))
        assertEquals("zh-cn-voice-2", settings.ttsVoiceFor("zh-CN"))
        assertEquals("zh-cn-voice-2", settings.ttsVoiceFor("cmn-Hans-CN"))
    }

    @Test
    fun `ttsVoiceFor falls back to legacy voice if matching language`() {
        val settingsEn = AppSettings(ttsVoice = "en-us-legacy")
        assertEquals("en-us-legacy", settingsEn.ttsVoiceFor("en"))
        assertEquals("", settingsEn.ttsVoiceFor("zh"))

        val settingsZh = AppSettings(ttsVoice = "cmn-hans-legacy")
        assertEquals("cmn-hans-legacy", settingsZh.ttsVoiceFor("zh"))
        assertEquals("", settingsZh.ttsVoiceFor("en"))
    }
}
