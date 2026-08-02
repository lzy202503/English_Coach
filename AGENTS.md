# AI 情境英语教练 — Codex 接手说明

## 开始前必读

1. `README.md`：产品、架构、运行和当前验证状态。
2. `docs/superpowers/specs/2026-08-02-complete-product-and-skill-platform-design.md`：已确认的完整规格。
3. `SKILLS_GUIDE.md`：14 个运行时 Skill 与修改规则。
4. `TESTING_GUIDE.md`：指标、152 条用例、自动/人工执行和发布门槛。
5. `CHANGELOG.md` 与 `docs/decisions/`：版本变化和架构取舍。
6. `ANDROID_README.md`：Android 安装、连接和平台差异。

## 产品北极星

帮助中文母语学习者在真实场景中，把英语说准确、说得体、说得出来。用户描述意图或直接说中英混合内容，不需要选择翻译/老师模式；系统自动路由，提供英文表达、中文教学、情境演练，并在确认后沉淀为本地场景胶囊。

主链路：

```text
系统语音识别/键盘 → 可编辑草稿 → POST /v1/coach
→ 14个Skills按需编排 → coach-v2结构响应
→ 双语气泡 + 自动朗读 → 可确认胶囊 → FSRS复习/迁移演练
```

## 代码地图

| 区域 | 关键文件 |
|---|---|
| iOS UI | `ContentView.swift`、`CapsuleViews.swift`、各 Evaluation View |
| iOS 状态/存储 | `ConversationViewModel.swift`、`CapsuleStore.swift`、`EvaluationStore.swift` |
| iOS 系统能力 | `SpeechRecognizer.swift`、`SpeechPlayer.swift`、`ModelConfiguration.swift` |
| Android UI | `MainActivity.kt`、`ExperienceScreens.kt` |
| Android 状态/存储 | `MainViewModel.kt`、`CapsuleStore.kt`、`EvaluationStore.kt` |
| Android 系统能力 | `SpeechController.kt`、`SpeechPlayer.kt`、`Configuration.kt` |
| 网络与契约 | 两端 `Models` / `RewriteService`、`server/contracts/coach-v2.schema.json` |
| Skill 后端 | `server/server.py`、`skill_runtime.py`、`coach_contract.py`、`review_scheduler.py` |
| 测试资产 | `test-data/test_cases_v1.0.json`、`test_cases_v2.0_supplement.json` |

## 不可破坏的契约

- 意图：`express / polish / teach / clarify / scenario / practice / review`。
- UI只读取结构化 `coach-v2`，不从模型自由文本猜字段。
- 人名、数字、日期、金额、否定、条件和承诺强度改变属于硬失败。
- 模型不能静默写知识库；`capsuleProposal.requiresConfirmation` 必须为 `true`。
- 默认不保存原始录音；不得在日志、导出或版本库写 API Key。
- 正式模式走 Skill 后端；开发直连不是完整产品能力，不能替代发布评测。
- iOS/Android 的功能和信息结构必须同步，平台系统组件允许遵循各自规范。

## 修改检查表

响应结构或 Skill 改动时必须同步：

1. `server/contracts/coach-v2.schema.json`、后端 Mock/校验/测试。
2. iOS `Models.swift`、`RewriteService.swift` 和消费字段的 SwiftUI。
3. Android `Models.kt`、`RewriteService.kt` 和 Compose UI。
4. Skill 的规则、Schema、示例和 eval。
5. `TESTING_GUIDE.md`、测试数据、`CHANGELOG.md`，重大取舍再写 ADR。

本地验证：

```powershell
server\.venv\Scripts\python.exe -m unittest discover -s server\tests -v
server\.venv\Scripts\python.exe scripts\validate_project.py
cd android
.\gradlew.bat :app:assembleDebug --offline --no-daemon
```

iOS 必须在 Mac/Xcode 最终编译；Windows 静态检查不能替代 Apple SDK 验证。真实模型质量必须配置合法 LLM 后运行 76 条自动用例并完成人工抽检，Mock 通过只表示工程链路可用。

