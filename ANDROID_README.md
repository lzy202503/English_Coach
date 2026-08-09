# Android 安装、运行与验收

Android 客户端使用 Kotlin + Jetpack Compose，与 iOS 共享产品信息架构、`coach-v2` 响应契约、Skill 后端、场景胶囊模型和 178 条测试资产。

## 最省事的模拟器测试

1. 在 Android Studio 的 Device Manager 启动 API 35、带 Google APIs 或 Google Play 的模拟器。
2. 在项目 `android` 目录运行 `gradlew.bat :app:installDebug`，或把 `app/build/outputs/apk/debug/app-debug.apk` 拖进模拟器。
3. 开发直连可直接使用 HTTPS 模型地址；连接本机 Skill 后端时填 `http://10.0.2.2:8787`，不要填 `localhost`。
4. 模拟器语音识别依赖镜像内的 Google 语音服务；键盘输入可完成除真机 ASR 外的全部流程测试。

## 环境

- Android Studio（支持 Android Gradle Plugin 8.9）
- JDK 17
- Android SDK 35、Build Tools 35.0.0
- Gradle 8.11.1（项目 Wrapper 已固定）
- Android 8.0 / API 26 或更高版本

## Android Studio 运行

1. 打开 Android Studio，选择项目中的 `android/` 目录，不要打开仓库根目录。
2. `Settings → Build Tools → Gradle` 将 Gradle JDK 设为 JDK 17。
3. 等待 Gradle Sync；如果提示缺少 SDK，安装 Android 35 与 Build Tools 35.0.0。
4. 连接已开启 USB 调试的手机，或创建 API 35 模拟器。
5. 点击 Run，首次使用话筒时允许录音权限。

命令行构建：

```powershell
cd android
$env:JAVA_HOME="你的JDK17目录"
$env:ANDROID_HOME="你的Android SDK目录"
.\gradlew.bat :app:assembleDebug --no-daemon
```

构建输出和可分享副本位于：

```text
android/app/build/outputs/apk/debug/app-debug.apk
dist/AIContextCoach-v2.2.0-debug.apk（发布交接时由构建产物复制）
```

把 APK 发到手机后允许“安装未知应用”即可安装。它使用调试签名，仅供测试；应用商店或外部分发需要创建 release keystore、修改包名并构建签名 AAB/APK。

## 连接 Skill 后端

先按根目录 `README.md` 启动 `server/server.py`，再在 App 的“我的 → 模型配置”中选择“Skill 后端”。

| 设备 | Base URL |
|---|---|
| Android Studio 模拟器 | `http://10.0.2.2:8787` |
| 手机与电脑同网 | `https://你的局域网可访问域名` |
| 已部署后端 | `https://你的域名` |

安全配置只为 `10.0.2.2`、`127.0.0.1` 与 `localhost` 放行明文 HTTP。真实手机访问电脑局域网 IP 时应使用 HTTPS；不要为了方便全局开启 cleartext。

## 功能对等

| 产品能力 | Android 实现 | iOS 实现 |
|---|---|---|
| 场景启动页、对话和四页签 | Jetpack Compose | SwiftUI |
| 语音转写 | 系统默认 `SpeechRecognizer`，由系统选择本地或联网服务；失败保留草稿 | Apple Speech |
| 自动朗读 | `TextToSpeech` | `AVSpeechSynthesizer` |
| 可编辑语音草稿 | 支持，默认不自动发送 | 支持，默认不自动发送 |
| 胶囊存储 | SharedPreferences JSON | Application Support JSON |
| 能力胶囊 | 主动回忆、至少五轮有效沟通、分支重练、迁移、行为证据 | 同功能与状态 |
| 复习 | 行为结果自动排期，后端 FSRS + 本地降级 | 同功能与状态 |
| Key 保护 | Android Keystore AES-GCM | iOS Keychain |
| 导出 | Android Sharesheet | SwiftUI ShareLink |
| 测试 | 76 自动 + 76 人工 | 76 自动 + 76 人工 |

权限弹窗、系统分享、字体、TTS 声音和系统识别服务遵循平台规范，因此功能与信息结构一致，不承诺像素级或系统组件外观完全相同。

## 已完成验证

- JDK 17、SDK 35、Build Tools 35.0.0 实际配置。
- `:app:assembleDebug` 成功，Kotlin 与 Compose 编译通过。
- v1 120 条和 v2 32 条测试集均打包进 APK。
- Android 公网明文 HTTP 被拒绝，开发白名单被限制在本机/模拟器地址。
- API35模拟器的本地引擎仍会在系统日志记录`zh-CN`语言包error 12，但应用不再强制选择该离线路径；默认服务随后进入`onStartOfSpeech`，用户流程未被错误12阻断。

仍需在至少一台带 Google 服务设备和一台中国大陆厂商设备上验证语音识别、TTS、蓝牙路由、权限拒绝/恢复和弱网；系统识别质量不是 App 能完全控制的。
