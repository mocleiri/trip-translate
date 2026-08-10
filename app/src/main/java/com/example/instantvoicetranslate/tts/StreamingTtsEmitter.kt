package com.example.instantvoicetranslate.tts

/**
 * Progressively emits complete clauses/sentences from streaming LLM translation tokens
 * directly to TTS to minimize conversational latency.
 */
class StreamingTtsEmitter(
    private val onSpeakChunk: (String) -> Unit,
) {
    private var spokenIndex = 0

    companion object {
        // CJK punctuation and newline delimiters
        private val CJK_CLAUSE_DELIMITERS = charArrayOf('。', '！', '？', '；', '\n')
    }

    /**
     * Called whenever new streamed text is accumulated during LLM generation.
     */
    fun onStreamedText(text: String) {
        var searchStart = spokenIndex
        while (searchStart < text.length) {
            val delimIndex = findNextDelimiter(text, searchStart)
            if (delimIndex == -1) break

            val chunk = text.substring(spokenIndex, delimIndex + 1).trim()
            if (chunk.isNotEmpty()) {
                onSpeakChunk(chunk)
            }
            spokenIndex = delimIndex + 1
            searchStart = spokenIndex
        }
    }

    /**
     * Called when translation generation finishes to emit any remaining trailing text.
     */
    fun onComplete(fullText: String) {
        if (spokenIndex < fullText.length) {
            val remaining = fullText.substring(spokenIndex).trim()
            if (remaining.isNotEmpty()) {
                onSpeakChunk(remaining)
            }
            spokenIndex = fullText.length
        }
    }

    private fun findNextDelimiter(text: String, fromIndex: Int): Int {
        for (i in fromIndex until text.length) {
            val c = text[i]
            if (c in CJK_CLAUSE_DELIMITERS) {
                return i
            }
            // Latin sentence enders (. ! ?) followed by whitespace or at the end
            if (c == '.' || c == '!' || c == '?' || c == ';') {
                if (i + 1 >= text.length || text[i + 1].isWhitespace()) {
                    return i
                }
            }
        }
        return -1
    }
}
