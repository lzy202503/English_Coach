package com.example.nativeenglish

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class ConfigurationStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("model_configuration", Context.MODE_PRIVATE)
    var mode: ModelMode
        get() = runCatching { ModelMode.valueOf(prefs.getString("mode", null) ?: "MOCK") }.getOrDefault(ModelMode.MOCK)
        set(value) { prefs.edit().putString("mode", value.name).apply() }
    var baseUrl: String
        get() = prefs.getString("base_url", "https://api.example.com/v1") ?: ""
        set(value) { prefs.edit().putString("base_url", value).apply() }
    var model: String
        get() = prefs.getString("model", "model-name") ?: ""
        set(value) { prefs.edit().putString("model", value).apply() }
    var automaticPlayback: Boolean
        get() = prefs.getBoolean("automatic_playback", true)
        set(value) { prefs.edit().putBoolean("automatic_playback", value).apply() }
    var automaticVoiceSend: Boolean
        get() = prefs.getBoolean("automatic_voice_send", false)
        set(value) { prefs.edit().putBoolean("automatic_voice_send", value).apply() }

    fun saveApiKey(value: String) {
        if (value.isBlank()) { prefs.edit().remove("key_cipher").remove("key_iv").apply(); return }
        val encrypted = encryptApiKey(value)
        prefs.edit().putString("key_cipher", encrypted.first)
            .putString("key_iv", encrypted.second).apply()
    }

    fun saveConnectionSettings(mode: ModelMode, baseUrl: String, model: String, apiKey: String) {
        val editor = prefs.edit().putString("mode", mode.name)
            .putString("base_url", baseUrl).putString("model", model)
        if (apiKey.isBlank()) {
            editor.remove("key_cipher").remove("key_iv")
        } else {
            val encrypted = encryptApiKey(apiKey)
            editor.putString("key_cipher", encrypted.first).putString("key_iv", encrypted.second)
        }
        check(editor.commit()) { "无法保存模型连接配置" }
    }

    private fun encryptApiKey(value: String): Pair<String, String> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        return Base64.encodeToString(cipher.doFinal(value.toByteArray()), Base64.NO_WRAP) to
            Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
    }
    fun loadApiKey(): String = runCatching {
        val encrypted = Base64.decode(prefs.getString("key_cipher", ""), Base64.NO_WRAP)
        val iv = Base64.decode(prefs.getString("key_iv", ""), Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        String(cipher.doFinal(encrypted))
    }.getOrDefault("")

    fun validationError(): String? {
        return validationError(mode, baseUrl, model, loadApiKey().isNotBlank())
    }

    companion object {
        fun validationError(mode: ModelMode, baseUrl: String, model: String, hasApiKey: Boolean): String? {
        if (mode == ModelMode.MOCK) return null
        val url = baseUrl.trim()
        val localBackend = mode == ModelMode.BACKEND && (url.startsWith("http://10.0.2.2") || url.startsWith("http://127.0.0.1") || url.startsWith("http://localhost"))
        if (!url.startsWith("https://") && !localBackend) return "请输入HTTPS地址；本地Skill后端可使用10.0.2.2、127.0.0.1或localhost。"
        if (mode == ModelMode.DIRECT && model.isBlank()) return "请填写模型名称。"
        if (mode == ModelMode.DIRECT && !hasApiKey) return "开发直连必须填写API Key。"
        return null
        }
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("native_english_llm_key", null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder("native_english_llm_key", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        return generator.generateKey()
    }
}
