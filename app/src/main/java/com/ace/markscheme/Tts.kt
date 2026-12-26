package com.ace.markscheme

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class Speaker(ctx: Context) {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String = ""

    init {
        try {
            tts = TextToSpeech(ctx.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ready = true
                    if (pending.isNotEmpty()) { speakNow(pending); pending = "" }
                }
            }
        } catch (e: Throwable) { tts = null }
    }

    fun speak(text: String) {
        if (!ready) { pending = text; return }
        speakNow(text)
    }

    private fun speakNow(text: String) {
        try {
            val t = tts ?: return
            t.language = if (Text.isArabic(text)) Locale("ar") else Locale.UK
            t.setSpeechRate(0.95f)
            t.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, "ms")
        } catch (e: Exception) { }
    }

    fun stop() {
        try { tts?.stop() } catch (e: Exception) { }
    }

    fun release() {
        try { tts?.shutdown() } catch (e: Exception) { }
        tts = null
    }
}
