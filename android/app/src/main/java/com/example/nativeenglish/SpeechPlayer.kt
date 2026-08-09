package com.example.nativeenglish

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

class SpeechPlayer(context: Context, private val onError: (String) -> Unit = {}) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(context, this)
    private var ready = false
    private var pending: List<SpokenSegment>? = null
    var lastError: String? = null
        private set
    override fun onInit(status: Int) {
        ready = status == TextToSpeech.SUCCESS
        if (!ready) { lastError = "系统文字转语音服务初始化失败，请安装或启用系统语音服务。"; onError(lastError!!); pending = null; return }
        pending?.let { queued -> pending = null; speak(queued) }
    }
    fun speak(segments: List<SpokenSegment>) {
        val usable = segments.filter { it.text.isNotBlank() }
        if (usable.isEmpty()) return
        if (!ready) { pending = usable; return }
        lastError = null
        tts.stop()
        usable.forEachIndexed { index, segment ->
            val locale = if (segment.language.startsWith("zh")) Locale.SIMPLIFIED_CHINESE else Locale.US
            if (tts.isLanguageAvailable(locale) < TextToSpeech.LANG_AVAILABLE) { lastError = "当前设备缺少${if(segment.language.startsWith("zh"))"中文" else "英文"}语音包。"; onError(lastError!!); return@forEachIndexed }
            tts.language = locale
            val result = tts.speak(segment.text, if (index == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, "coach-${System.nanoTime()}-$index")
            if (result == TextToSpeech.ERROR) { lastError = "朗读失败，请检查系统文字转语音设置。"; onError(lastError!!) }
        }
    }
    fun stop() = tts.stop()
    fun shutdown() { tts.stop(); tts.shutdown() }
}
