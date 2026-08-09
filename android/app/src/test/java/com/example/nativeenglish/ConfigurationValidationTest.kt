package com.example.nativeenglish

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigurationValidationTest {
    @Test fun directModeUsesCurrentInputValues() {
        assertNull(ConfigurationStore.validationError(ModelMode.DIRECT, "https://api.example.com/v1", "model-name", true))
    }

    @Test fun directModeExplainsMissingKey() {
        assertEquals("开发直连必须填写API Key。", ConfigurationStore.validationError(ModelMode.DIRECT, "https://api.example.com/v1", "model-name", false))
    }

    @Test fun backendAllowsEmulatorDevelopmentAddressWithoutKey() {
        assertNull(ConfigurationStore.validationError(ModelMode.BACKEND, "http://10.0.2.2:8787", "", false))
    }

    @Test fun insecureDirectAddressIsRejected() {
        assertEquals("请输入HTTPS地址；本地Skill后端可使用10.0.2.2、127.0.0.1或localhost。", ConfigurationStore.validationError(ModelMode.DIRECT, "http://api.example.com/v1", "model-name", true))
    }
}
