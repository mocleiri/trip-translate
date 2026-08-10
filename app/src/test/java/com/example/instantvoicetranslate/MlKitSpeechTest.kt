package com.example.instantvoicetranslate

import com.google.mlkit.genai.speechrecognition.SpeechRecognizerOptions
import com.google.mlkit.genai.speechrecognition.speechRecognizerOptions
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.util.Locale

class MlKitSpeechTest {
    @Test
    fun testOptionsConfiguration() {
        val options = speechRecognizerOptions {
            locale = Locale.US
            preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
        }
        assertNotNull(options)
    }

    @Test
    fun testChineseOptionsConfiguration() {
        val options = speechRecognizerOptions {
            locale = Locale.SIMPLIFIED_CHINESE
            preferredMode = SpeechRecognizerOptions.Mode.MODE_BASIC
        }
        assertNotNull(options)
    }
}
