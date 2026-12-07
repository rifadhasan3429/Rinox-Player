package com.rifad.riboard

object NativeDictEngine {
    private var isLoaded = false

    init {
        try {
            System.loadLibrary("riboard_engine")
            isLoaded = true
        } catch (_: Throwable) {
            isLoaded = false
        }
    }

    fun isReady(): Boolean = isLoaded

    external fun nativeInsertWord(word: String, freq: Int, isBangla: Boolean)
    external fun nativeInsertBulk(words: Array<String>, isBangla: Boolean)
    external fun nativeGetSuggestions(prefix: String, isBangla: Boolean, limit: Int): Array<String>
    external fun nativeLearnBigram(prevWord: String, nextWord: String)
    external fun nativeGetNextWords(prevWord: String, limit: Int): Array<String>
}
