package com.example.nativeenglish

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

class SpeechController(private val context: Context, private val onState: (Boolean, String, String?) -> Unit) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    var listening = false; private set
    private var latest = ""

    fun start() {
        destroy()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { onState(false, "", "当前设备没有可用的语音识别服务。"); return }
        recognizer = runCatching {
            if (Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
        }.getOrElse { SpeechRecognizer.createSpeechRecognizer(context) }
        recognizer?.setRecognitionListener(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(context))
        }
        latest = ""; listening = true; onState(true, "", null)
        runCatching { recognizer?.startListening(intent) }.onFailure { listening=false; onState(false,"","录音启动失败：${it.message}") }
    }
    fun stop() { if (listening) recognizer?.stopListening() }
    fun destroy() { recognizer?.cancel(); recognizer?.destroy(); recognizer = null; listening = false }
    private fun update(bundle: Bundle?, final: Boolean) {
        latest = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull() ?: latest
        if (final) listening = false
        onState(listening, latest, null)
    }
    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit
    override fun onError(error: Int) { listening = false; onState(false, latest, "语音识别失败（$error），请重试或改用文字输入。") }
    override fun onResults(results: Bundle?) = update(results, true)
    override fun onPartialResults(partialResults: Bundle?) = update(partialResults, false)
    override fun onEvent(eventType: Int, params: Bundle?) = Unit
}
