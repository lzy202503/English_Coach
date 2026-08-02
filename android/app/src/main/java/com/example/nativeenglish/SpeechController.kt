package com.example.nativeenglish

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Thin wrapper around the device's default recognition service.
 *
 * The app intentionally does not force on-device/offline recognition. Android documents
 * EXTRA_PREFER_OFFLINE=false as allowing either network or offline engines, which avoids
 * failing on devices that expose an on-device service but have no zh-CN language pack.
 * Source: https://developer.android.com/reference/android/speech/RecognizerIntent#EXTRA_PREFER_OFFLINE
 */
class SpeechController(
    private val context: Context,
    private val onState: (Boolean, String, String?) -> Unit
) : RecognitionListener {
    private var recognizer: SpeechRecognizer? = null
    private var latest = ""
    private var destroyed = false

    var listening = false
        private set

    fun start() {
        destroyed = false
        releaseRecognizer()
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onState(false, latest, "这台设备暂时没有可用的系统语音识别服务。你仍可直接使用文字输入。")
            return
        }

        latest = ""
        startRecognizer(languageTag = "zh-CN")
    }

    fun stop() {
        if (listening) recognizer?.stopListening()
    }

    fun destroy() {
        destroyed = true
        releaseRecognizer()
    }

    private fun startRecognizer(languageTag: String?) {
        recognizer = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }
            .getOrElse {
                listening = false
                onState(false, latest, "系统语音识别启动失败。你仍可保留当前文字并继续输入。")
                return
            }
            .also { it.setRecognitionListener(this) }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            languageTag?.let { putExtra(RecognizerIntent.EXTRA_LANGUAGE, it) }
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            // Do not force an offline engine. The default lets the system choose the most
            // compatible local or network recognizer without exposing that choice to users.
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false)
        }

        listening = true
        onState(true, latest, null)
        runCatching { recognizer?.startListening(intent) }
            .onFailure {
                listening = false
                onState(false, latest, "录音没有成功开始。请再点一次话筒，或继续使用文字输入。")
            }
    }

    private fun releaseRecognizer() {
        // destroy() is sufficient here. Calling cancel() immediately before destroy() can
        // dispatch ERROR_CLIENT from the old instance after a new session has started.
        recognizer?.destroy()
        recognizer = null
        listening = false
    }

    private fun update(bundle: Bundle?, final: Boolean) {
        latest = bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?: latest
        if (final) listening = false
        onState(listening, latest, null)
    }

    override fun onReadyForSpeech(params: Bundle?) = Unit
    override fun onBeginningOfSpeech() = Unit
    override fun onRmsChanged(rmsdB: Float) = Unit
    override fun onBufferReceived(buffer: ByteArray?) = Unit
    override fun onEndOfSpeech() = Unit

    override fun onError(error: Int) {
        if (destroyed) return

        listening = false
        onState(false, latest, errorMessage(error))
    }

    override fun onResults(results: Bundle?) = update(results, true)
    override fun onPartialResults(partialResults: Bundle?) = update(partialResults, false)
    override fun onEvent(eventType: Int, params: Bundle?) = Unit

    private fun errorMessage(error: Int): String = when (error) {
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没有听清内容，请靠近话筒再说一次。已输入的文字不会丢失。"
        SpeechRecognizer.ERROR_AUDIO -> "暂时无法使用麦克风，请检查是否被其他应用占用。"
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "需要麦克风权限才能听写，你也可以继续使用文字输入。"
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "网络语音识别暂时不可用，请重试或继续使用文字输入。"
        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "语音识别正在忙，请稍后再点一次话筒。"
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> "当前语音服务不支持这种语言，请继续使用文字输入。"
        SpeechRecognizer.ERROR_CLIENT -> "本次听写已结束，已输入的文字不会丢失。你可以再次点击话筒。"
        SpeechRecognizer.ERROR_SERVER,
        SpeechRecognizer.ERROR_SERVER_DISCONNECTED -> "系统语音服务暂时不可用，请稍后重试；也可以直接编辑文字并发送。"
        else -> "语音识别暂时失败，请重试或继续使用文字输入。已输入的文字不会丢失。"
    }
}
