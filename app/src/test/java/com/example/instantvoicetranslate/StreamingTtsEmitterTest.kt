package com.example.instantvoicetranslate

import com.example.instantvoicetranslate.tts.StreamingTtsEmitter
import org.junit.Assert.assertEquals
import org.junit.Test

class StreamingTtsEmitterTest {

    @Test
    fun testEnglishMultiSentenceStreaming() {
        val spokenChunks = mutableListOf<String>()
        val emitter = StreamingTtsEmitter { chunk -> spokenChunks.add(chunk) }

        emitter.onStreamedText("Hello")
        assertEquals(0, spokenChunks.size)

        emitter.onStreamedText("Hello world! ")
        assertEquals(listOf("Hello world!"), spokenChunks)

        emitter.onStreamedText("Hello world! How are you?")
        assertEquals(listOf("Hello world!", "How are you?"), spokenChunks)

        emitter.onComplete("Hello world! How are you?")
        assertEquals(listOf("Hello world!", "How are you?"), spokenChunks)
    }

    @Test
    fun testChineseMultiSentenceStreaming() {
        val spokenChunks = mutableListOf<String>()
        val emitter = StreamingTtsEmitter { chunk -> spokenChunks.add(chunk) }

        emitter.onStreamedText("你好")
        assertEquals(0, spokenChunks.size)

        emitter.onStreamedText("你好！今天天气")
        assertEquals(listOf("你好！"), spokenChunks)

        emitter.onStreamedText("你好！今天天气真好。")
        assertEquals(listOf("你好！", "今天天气真好。"), spokenChunks)

        emitter.onComplete("你好！今天天气真好。")
        assertEquals(listOf("你好！", "今天天气真好。"), spokenChunks)
    }

    @Test
    fun testUnpunctuatedSentenceEmitsOnComplete() {
        val spokenChunks = mutableListOf<String>()
        val emitter = StreamingTtsEmitter { chunk -> spokenChunks.add(chunk) }

        emitter.onStreamedText("Thank")
        emitter.onStreamedText("Thank you")
        emitter.onStreamedText("Thank you very much")
        assertEquals(0, spokenChunks.size)

        emitter.onComplete("Thank you very much")
        assertEquals(listOf("Thank you very much"), spokenChunks)
    }

    @Test
    fun testDecimalNumbersNotSplit() {
        val spokenChunks = mutableListOf<String>()
        val emitter = StreamingTtsEmitter { chunk -> spokenChunks.add(chunk) }

        emitter.onStreamedText("The value is 3.14")
        assertEquals(0, spokenChunks.size)

        emitter.onStreamedText("The value is 3.14 in total.")
        assertEquals(listOf("The value is 3.14 in total."), spokenChunks)

        emitter.onComplete("The value is 3.14 in total.")
        assertEquals(listOf("The value is 3.14 in total."), spokenChunks)
    }
}
