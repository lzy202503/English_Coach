# AI 情境英语教练 v2.4

帮助中文母语学习者在真实场景中，把英语说准确、说得体、说得出来。

它不是单句翻译器：用户可以直接描述“我不知道怎么劝爸爸戒烟”“我想拒绝同事但以后还要合作”，系统理解目标、关系和风险，推荐自然英文与沟通策略，再把这次学习沉淀为可查看、可演练、可复习的场景胶囊。

## 已实现

- iOS SwiftUI 与 Android Jetpack Compose 原生客户端，产品信息架构一致：场景、胶囊、复习、我的。
- 首页采用“场景启动器”而非聊天窗口：先突出真实沟通难题，发送后才进入场景内对话。
- 点击话筒实时转写；停止后默认保留为可编辑草稿，点击发送才调用模型。可选开启停止后自动发送。
- 中文、英文、中英混合共用一个输入框，不需要选择语言或翻译/老师模式。
- 自动识别表达、润色、教学、澄清、场景推荐、实战演练和复习意图。
- 中文教练解释 + 英文目标表达，具体讲解搭配、句式、语气和文化效果；回答后自动朗读英文重点。
- 场景胶囊本地优先保存；用户确认后才写入，同名场景会合并生长。
- 胶囊既是“马上要用”的沟通手册，也是“我想练会”的能力闭环：主动回忆、至少五轮有效应答、分支改进、迁移和现实使用。
- 删除无证据的掌握百分比和四档自评；能力状态只由可追溯的学习行为推进，复习排期自动生成。
- 场景回答优先给可直接使用的英语，并比较温和、协作、坚定版本的词组和句式差异，避免退化成泛泛的“语文/沟通教练”。
- 22 个可校验运行时 Skill 管控路由、混输理解、意义保持、语用、教学、角色一致性、剧情分支、学习证据、隐私和评测。
- App 内自动测评和人工测试：178 条用例，84 条自动文字 + 94 条语音/系统/人工；其中新增 10 条完整五至八轮场景，结果与耗时自动保存并导出 CSV/JSON。
- Mock、Skill 后端、OpenAI-compatible 开发直连三种运行方式。

## 架构

```mermaid
flowchart TB
    I["iPhone：SwiftUI + Apple Speech + AVSpeechSynthesizer"]
    A["Android：Compose + SpeechRecognizer + TextToSpeech"]
    S["共享 Skill API：22 Skills + coach-v2 契约 + FSRS"]
    L["OpenAI-compatible LLM"]
    K1["iOS 本地胶囊/评测/Keychain"]
    K2["Android 本地胶囊/评测/Keystore"]
    I --> S
    A --> S
    S --> L
    I --> K1
    A --> K2
```

手机系统负责录音、语音转文字、朗读、权限、分享和本地存储；外部 LLM 负责理解和生成。它不是“全部使用苹果自有技术”，Android 也不依赖 Apple。完整 Skill 只在共享后端模式执行。

## 目录

| 路径 | 内容 |
|---|---|
| `NativeEnglishDemo.xcodeproj` / `NativeEnglishDemo/` | iOS 工程与 Swift 源码 |
| `android/` | Android Studio 工程与 Kotlin 源码 |
| `server/` | 零 Web 框架 Skill API、22 个 Skill、FSRS、契约和测试 |
| `test-data/` | v1 回归集与 v2 补充集，共 178 条 |
| `SKILLS_GUIDE.md` | 每个运行时 Skill 的职责和维护方法 |
| `TESTING_GUIDE.md` | 指标、用例逻辑、覆盖比例、执行与导出 |
| `docs/product/PRODUCT_PRD.md` | 整产品PRD：定义、流程、需求、技术、指标、测试数据、模型依据和风险 |
| `docs/product/EDUCATION_DESIGN.md` | 整产品教育方案：如何复习、练习、迁移并真正学会 |
| `docs/product/LEADER_REQUIREMENTS_CHECKLIST.md` | 组长要求与交付章节/证据逐项对照 |
| `docs/decisions/` | 架构决策记录 |
| `scripts/validate_project.py` | 无需 Xcode 的跨端静态检查 |
| `dist/` | Android 调试 APK、完整源码交接 ZIP 与 SHA-256 |

## 先运行 Skill 后端

Python 3.10+：

```powershell
cd server
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
$env:LLM_BASE_URL="https://你的供应商/v1"
$env:LLM_MODEL="模型名"
$env:LLM_API_KEY="你的密钥"
.\.venv\Scripts\python.exe server.py
```

不设置 `LLM_API_KEY` 时后端自动使用 Mock，但完整请求、Skill Trace、胶囊和 FSRS 流程仍可测试。真实模型需提供 OpenAI-compatible `POST /chat/completions` 接口。

接口：

- `GET /v1/health`、`GET /v1/skills`
- `POST /v1/coach`
- `POST /v1/evaluate`
- `POST /v1/review/schedule`
- `POST /v1/rewrite`：仅为旧客户端保留，已标记弃用

## Android 运行

1. 用 Android Studio 打开 `android/`。
2. 选择 JDK 17，安装 Android SDK 35 / Build Tools 35.0.0。
3. 运行 `app` 到 Android 8.0（API 26）或更高版本的手机/模拟器。
4. App 中进入“我的 → 模型配置”，选择“Skill 后端”。
5. 模拟器 URL 填 `http://10.0.2.2:8787`；真机填电脑局域网地址，例如 `http://192.168.1.10:8787`。真机的 HTTP 地址默认会被安全策略拒绝，建议用 HTTPS 反向代理；本地开发白名单仅包含模拟器/本机地址。

调试 APK 由 `android/app/build/outputs/apk/debug/app-debug.apk` 生成；发布前可复制为版本化文件并更新校验值。详细说明见 `ANDROID_README.md`。

## iOS 运行

1. 在 Mac 上用 Xcode 16+ 打开 `NativeEnglishDemo.xcodeproj`。
2. 在 Signing & Capabilities 选择开发团队，并把 Bundle Identifier 改成自己的唯一值。
3. 运行到 iOS 16+ 真机；首次录音允许麦克风和语音识别权限。
4. “模型配置”选择“Skill 后端”。模拟器可使用 `http://127.0.0.1:8787`；真机使用电脑可访问的 HTTPS 地址。

Windows 没有 Apple SDK，本次只能对 iOS 做工程接线和静态验证；最终签名、编译与 Apple Speech 真机行为必须在 Mac/Xcode 完成。

## 三种模型模式

| 模式 | 用途 | 是否可做模型质量结论 |
|---|---|---|
| Mock | 离线验证 UI、胶囊、评测和导出 | 否 |
| Skill 后端 | 完整产品能力与正式评测 | 是 |
| 开发直连 | 快速验证某个 OpenAI-compatible 模型 | 只能做基础兼容结论 |

正式发布不得把模型供应商 Key 打包进 App。iOS 直连 Key 使用 Keychain、Android 使用 Keystore，但这只降低本机泄露风险，不能防止分发后提取或滥用。

## 验证

```powershell
# 后端、Skill、HTTP 与 FSRS
server\.venv\Scripts\python.exe -m unittest discover -s server\tests -v

# 跨端契约、Xcode Sources、Info.plist、测试数量
server\.venv\Scripts\python.exe scripts\validate_project.py

# Android APK
cd android
gradlew.bat :app:assembleDebug --offline --no-daemon
```

当前已验证：16 项后端测试通过（含五轮门槛、八轮软上限、主动结束复盘、分支剧场、学习证据、真实供应商协议路径与`response_format`兼容降级）；22 个 Skill 全部通过包校验；Android 2.4.0 `assembleDebug` 成功；178 条测试数据可解析且两端均已接入。尚未执行外部真实 LLM 质量跑批、iOS Xcode 编译和双平台真机语音矩阵，不能把 Mock 结果描述为模型质量结论。

## 隐私与限制

- 默认不保存原始录音；本地保存转写、回答、胶囊、评分和耗时。
- 胶囊保存与数据导出都需要用户主动操作；导出内容可能含私人场景，只分享给可信人员。
- iOS Apple Speech 与 Android 系统识别服务的设备端/联网可用性由系统、语言和设备决定；中英混合语音的主要风险仍在 ASR。
- 当前 LLM 非流式，记录的是完整响应耗时，不是真实首字时间。
- 发音 Skill 会约束“证据不足时不打伪精确音素分”，但本版尚未实现音频级发音评分。
