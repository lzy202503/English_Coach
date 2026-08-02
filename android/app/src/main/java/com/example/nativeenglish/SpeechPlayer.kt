package com.example.nativeenglish

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class SpeechPlayer(context: Context) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context, this)
    private var ready = false
    override fun onInit(status: Int) { ready = status == TextToSpeech.SUCCESS }
    fun speak(segments: List<SpokenSegment>) {
        if (!ready) return
        tts.stop()
        segments.forEachIndexed { index, segment ->
            tts.language = if (segment.language.startsWith("zh")) Locale.SIMPLIFIED_CHINESE else Locale.US
            tts.speak(segment.text, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "coach-$index")
        }
    }
    fun stop() = tts.stop()
    fun shutdown() { tts.stop(); tts.shutdown() }
}
