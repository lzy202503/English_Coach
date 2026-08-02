# ADR-0004：原生Android客户端与共享产品契约

## 状态

已接受

## 日期

2026-08-02

## 背景

现有SwiftUI客户端不能运行在Android。产品要求两个平台在页面结构、教练行为、模型配置和评测能力上保持一致，同时尽量使用各自手机系统能力降低成本。

## 决策

1. 保留现有SwiftUI项目，新增Kotlin和Jetpack Compose原生Android项目。
2. 两个平台共用`RewriteResponse`结构、五种意图、LLM Prompt原则、Python后端、120条JSON测试集和评测门槛。
3. Android语音使用`SpeechRecognizer`：Android 12+优先检查设备端识别，不可用时回退系统默认服务。
4. Android朗读使用`TextToSpeech`，API Key使用Android Keystore保护。
5. 产品页面和功能保持等价；权限、系统分享、系统TTS声音等平台组件遵循各自系统外观，不追求像素级复制。

## 备选方案

### 将iOS和Android整体重写为Flutter

可以共享更多UI代码，但会重写已经完成的iOS客户端，且语音、权限、TTS仍需平台适配，因此当前阶段不采用。

### Kotlin Multiplatform

适合后续共享网络和模型层，但不能直接共享现有SwiftUI界面，初期工程复杂度高于收益，待两个客户端稳定后再评估。

## 后果

- 两个平台UI代码分别维护，需要用共享测试集和功能对照表防止行为漂移。
- Android设备和语音服务碎片化明显，必须扩大真机矩阵。
- 业务后端、模型契约和测试资产保持单一来源，修改时必须同时验证两端。
