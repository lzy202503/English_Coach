# AI 情境英语教练：完整产品与 Skill 平台设计

## 1. 文档状态

- 日期：2026-08-02
- 状态：待用户书面复核后实施
- 基线：iOS v1.2.0、Android 1.0.0、Python 演示后端
- 产品定位：帮助用户在真实场景中，把英语说准确、说得体、说得出来。

本设计覆盖当前已确认的完整范围，不按 P0/P1/P2 分批交付。工程内部仍按依赖关系实施，但以一次完整验收为交付条件。

## 2. 当前基线与约束

现有工程已经具备 iOS/Android 原生对话、语音转写、可编辑草稿、文字输入、自动朗读、Mock/直连/后端三种模型模式、自动评测、人工评测和 CSV/JSON 导出。缺口是：运行时 Skill 编排、场景/关系建模、系统化彩排、场景胶囊、个人知识库、复习调度、隐私记忆策略和完整跨端页面。

平台约束：

- iOS 保持 iOS 16+，使用 SwiftUI、Speech、AVFoundation、Keychain 和本地 Codable 存储。
- Android 保持 API 26+，使用 Kotlin、Jetpack Compose、SpeechRecognizer、TextToSpeech、Android Keystore 和本地 JSON 存储。
- Android 工程保持 AGP 8.9.x、Gradle 8.11.1、compileSdk 35，并固定 JDK 17；依据 Android 官方 AGP 8.9 兼容矩阵。
- 苹果 Speech recognizer 一次只面向一个 locale；设备端识别是否可用由 locale、系统资源和设备决定。不能承诺系统 ASR 对任意中英混说都准确。
- Android SpeechRecognizer 不是连续监听服务，必须在主线程使用并在结束时销毁；设备端识别只在 API 31+ 且系统提供服务时启用。
- 默认不保存原始音频，只保存用户确认发送的文字、教练回答、胶囊和评测记录。
- Windows 环境不能编译 iOS；iOS 最终签名、真机录音和 Xcode 编译必须在 Mac 上完成。
- 本次交付是可配置真实 LLM、可双端测试的完整 MVP，不包含商业发布所需的账户登录、付费、云同步、运营后台和商店签名材料。

## 3. 方案比较与选择

### 方案 A：双端各自内置完整 Prompt/Skill

优点是无需后端即可运行。缺点是规则重复、版本容易漂移、API Key 暴露、Skill 评测无法统一，且不同模型行为难以追踪。拒绝作为主方案；仅保留开发直连作为连接诊断和个人测试退路。

### 方案 B：原生双端 + 共享 Skill 后端 + 本地优先知识库

优点是 iOS/Android 共享同一套路由、Skill、Schema 和评测；API Key 保留在后端；用户内容默认留在设备；无需在 MVP 阶段引入账号系统。缺点是完整教练能力依赖网络，两个设备之间暂不自动同步。

这是采用的方案。

### 方案 C：改写为 Flutter/React Native + 云端账户知识库

优点是 UI 和本地逻辑复用率高，也便于跨设备同步。缺点是推翻现有两套原生工程、语音生命周期仍需平台桥接，并立即引入认证、数据库、合规和运维。当前收益不足以抵消迁移风险，拒绝。

## 4. 总体架构

```text
iOS SwiftUI / Android Compose
  ├─ 系统 ASR 与 TTS
  ├─ 对话、彩排、胶囊、复习、设置、评测 UI
  ├─ 本地 LearnerProfile / Capsule / Review / Evaluation Store
  ├─ 本地检索、隐私确认、导出与删除
  └─ Coach API Client
          │ HTTPS JSON
          ▼
Python Skill Backend
  ├─ 请求校验与敏感数据最小化
  ├─ interaction-intent-router
  ├─ 按需 Skill 编排
  ├─ OpenAI-compatible Provider Adapter
  ├─ 确定性输出校验与一次修复重试
  ├─ Skill trace、延迟与 token 指标
  └─ Mock Provider / 真实 Provider
```

后端默认无状态：客户端只发送本轮所需的最近对话、学习者摘要和最多五个相关胶囊摘要。长期知识库不静默上传，不在演示后端持久化。

## 5. 运行时 Skill 体系

每个 Skill 存放在 `server/skills/<skill-name>/`，至少包含 `SKILL.md`、`schemas/input.schema.json`、`schemas/output.schema.json`、`examples/` 和 `evals/`。详细规则放在 `references/`；确定性检查放在 `scripts/`。Skill 不允许依赖隐藏的模型思维过程，只约束可观察输入、步骤和结构化输出。

### 5.1 必须实现的 Skills

1. `route-coach-intent`
   - 路由表达、润色、教学、澄清、场景咨询、彩排、胶囊复用和知识问答。
   - 置信度不足时最多提出一个高价值澄清问题。

2. `understand-mixed-language`
   - 提取中英混合输入中的人物、关系、目标、限制、事实、情绪和保留术语。
   - 不把 code-switching 自动判为错误。

3. `control-learner-level`
   - 根据用户自报水平、历史表现和当前任务限制词汇、句长、讲解密度与练习难度。
   - 单次输入不能被当作正式 CEFR 定级。

4. `preserve-user-meaning`
   - 保持人物、专名、数字、日期、否定、条件、情态和承诺强度。
   - 与代码级实体检查共同构成硬门槛。

5. `coach-english-form`
   - 处理语法、搭配、用词、句式、自然度和口语可说性。
   - 每轮只解释最有迁移价值的 1 至 3 点。

6. `coach-english-pragmatics`
   - 根据权力关系、熟悉程度、渠道、地区、目标和情绪风险控制礼貌、直接度、语域和沟通策略。
   - 提供推荐表达及必要的温和/直接备选，不制造文化刻板印象。

7. `compose-teaching-response`
   - 统一组织推荐英文、中文含义、改进解释、关键语言点、替代表达、例句、朗读片段和下一步动作。

8. `direct-scenario-rehearsal`
   - 支持示范、引导彩排、无提示实战、难度变化、自然对话和结束复盘。
   - 反馈默认在一个小回合结束后给出，除非错误导致含义或礼貌风险。

9. `generate-transfer-practice`
   - 保持语言功能相同但改变人物、场合或压力，验证用户能否迁移而非背句子。

10. `govern-pronunciation-feedback`
    - 没有音频或可靠发音评分时禁止声称检测到具体音素错误。
    - 将“ASR 未识别”与“确定的发音错误”分开。

11. `curate-scenario-capsule`
    - 从完成的场景中提出胶囊新增/合并/成长建议，不直接写入。
    - 标注来源为用户原话、AI 建议、彩排表现或用户确认。

12. `guard-communication-boundary`
    - 保证建议服务于英语沟通学习；拦截操控、欺骗、危险和泛化人生指导。

13. `guard-privacy-and-memory`
    - 识别明显 PII/秘密，限制历史和胶囊上送，禁止未经确认的长期记忆写入。

14. `grade-coach-response`
    - 输出意义保真、语用得体、自然度、教学价值、可练习性、安全和结构完整性分数及失败原因。
    - LLM 评分只作为软指标；实体、Schema、延迟和错误率由代码评分。

### 5.2 每轮编排规则

每次首先运行路由和安全预检，然后只选择完成任务所需的 Skill。普通润色不调用彩排或胶囊生成；进入练习才调用彩排；场景完成或用户主动收藏时才生成胶囊建议。一次普通回复最多使用三项生成型 Skill，再通过保真、安全和 Schema 校验器复核，避免 Skill 堆叠造成成本与冲突。

### 5.3 失败处理

- 路由失败：回退为 `clarify`，只询问一个问题。
- Provider 不支持 JSON mode：使用普通响应并抽取最外层 JSON。
- JSON 不完整：使用低温度修复请求一次；仍失败则返回可读错误，不保存胶囊。
- 保真硬检查失败：要求模型依据失败字段修复一次；仍失败则不展示为推荐答案。
- Skill 文件缺失或 Schema 非法：服务启动失败，防止悄悄裸奔。
- 真实 LLM 不可用：返回明确的网络/鉴权/限流错误；只有用户主动选择 Mock 时才返回 Mock 内容。

## 6. API 与共享数据契约

### 6.1 `POST /v1/coach`

请求包括：

- `requestId`、`conversationId`
- `text`、`inputMode`
- 最近最多八条 `history`
- `learnerProfile` 摘要
- 最多五条 `relevantCapsules` 摘要
- `rehearsalState`（可空）
- `preferences`：英式/美式、解释语言、难度、自动朗读

响应包括：

- `intent`、`routeConfidence`
- `scenarioFrame`：目标、人物、关系、场合、语气和风险
- `coachReplyChinese`
- `recommendedExpressions`
- `learningPoints`
- `spokenSegments`
- `clarification`
- `suggestedActions`
- `rehearsalUpdate`
- `capsuleProposal`
- `skillTrace`
- `metrics`：总耗时、Provider 耗时、模型、token（供应商提供时）
- `contractVersion`

两端不得解析自由文本来推断业务状态，只消费明确字段。

### 6.2 其他端点

- `GET /v1/health`：服务、Skill 清单和 Provider 配置状态。
- `POST /v1/connection-test`：真实模型连接测试，不写入数据。
- `POST /v1/evaluate`：批量评测指定用例并返回逐项评分。
- `GET /v1/skills`：返回 Skill 名称、版本、哈希和启用状态，不返回密钥。
- `POST /v1/review/schedule`：依据卡片状态和用户评分计算下一次复习时间；无服务时客户端使用固定保守间隔降级。

保留 `/v1/rewrite` 兼容旧客户端一个版本，并在响应头标记废弃。

## 7. 场景胶囊、知识库与复习

### 7.1 胶囊结构

胶囊包含：标题、封面种子、场景摘要、人物关系、沟通目标、推荐表达、备选表达、语言点、沟通策略、常见风险、用户原表达、彩排记录、掌握度、标签、来源、创建/更新时间和复习状态。

封面使用确定性的本地图形模板：按场景类别选择渐变、图标和简短标题，不在 MVP 中调用图像生成 API，避免额外成本、等待和版权风险。后续可以把 AI 生图作为可选增强，不影响胶囊结构。

### 7.2 写入规则

- AI 只能返回 `capsuleProposal`。
- 对话结束、用户收藏或彩排复盘后展示确认面板。
- 用户可以编辑标题、表达和标签后保存。
- 合并现有胶囊前显示差异；不静默覆盖用户内容。
- 所有胶囊可搜索、编辑、删除和导出。

### 7.3 两种打开方式

- 沟通手册：直接查看场景策略、推荐话术、关键语言点和历史成长。
- 实战演练：选择角色和难度，进入示范、引导或无提示模式；结束后回写表现和下一步练习建议。

### 7.4 复习

复习中心按到期时间显示“今天练什么”。卡片评分为忘记、困难、一般、轻松；后端使用 FSRS 实现计算，客户端保存卡片状态和 review log。复习内容混合主动回忆、选表达、补全、跟读和迁移场景，LLM 负责生成变体，调度算法负责时间。

## 8. 用户体验与跨平台设计契约

### 8.1 主导航

四个一级入口保持双端一致：

1. `教练`：对话和当前彩排。
2. `胶囊`：个人沟通手册与场景演练入口。
3. `复习`：今日任务、掌握度与复习历史。
4. `我的`：学习者设置、模型配置、隐私、导出和开发者评测。

自动/人工评测不占普通用户首页工具栏，放入“我的 → 开发者与评测”。

### 8.2 教练页

- 空状态提供三个可直接开始的真实场景示例，不显示模式选择。
- 输入框统一接受语音和文字；语音实时转写进入同一可编辑草稿。
- 默认录音结束后不自动发送；用户可在设置中开启自动发送。
- 发送后气泡显示实时计时；收到结构化回答后自动朗读核心英文。
- AI 气泡首先展示推荐英文与一句中文教练说明；解释、备选和例句可展开。
- 建议动作作为可访问的按钮，进入彩排时出现清晰的角色和目标条。
- 录音开始时停止当前朗读；用户可随时停止朗读和取消请求。

### 8.3 设计一致性

共享颜色、字号、间距、圆角、图标语义、页面状态和文案。iOS 使用系统导航和 SF Symbols，Android 使用 Material 3 与对应图标；系统权限、返回手势和分享面板遵循各自平台，不追求像素级复制。

关键交互目标至少 44pt（iOS）/48dp（Android），支持 Dynamic Type/系统字体缩放、屏幕阅读器标签、颜色对比、减少动态效果和横屏/窄屏基本适配。

## 9. 模型配置与安全

### 9.1 三种模式

- Mock：离线验证全部页面和固定业务路径，明确显示“模拟数据”。
- 开发直连：在设备安全存储中保存个人 API Key，仅用于个人测试；使用简化的单请求 Skill 契约，不宣称具备生产级 Skill 隔离。
- Skill 后端：正式完整模式。手机只保存后端 URL；Provider Key 通过环境变量留在服务端。

### 9.2 后端配置

通过 `.env` 或系统环境变量配置 Base URL、API Key、模型、超时、最大并发和允许的客户端来源。仓库只提供 `.env.example`。日志默认不写完整用户文本和密钥。

### 9.3 输入与记忆安全

- 限制请求正文、历史条数、胶囊数量和各字段长度。
- 对客户端提供的 Skill 名、系统指令和角色字段使用白名单，用户不能覆盖系统路由。
- 远端模型输出视为不可信数据，必须通过 Schema、枚举、长度和 URL 检查。
- 导出前显示包含个人内容的提示；删除操作要求确认并立即更新本地文件。

## 10. 评测体系

### 10.1 自动指标

- Skill 触发准确率、误触发率和调用顺序。
- JSON/Schema 通过率。
- 数字、专名、否定、日期、情态和承诺强度保真。
- 预期澄清行为、回答字段完整度和安全拒答。
- 总耗时、Provider 耗时、P50/P95、超时率、重试率、token 和估算成本。
- 胶囊提案是否遵循确认写入、复习状态是否可往返序列化。

### 10.2 人工指标

- ASR 可理解度。
- 意义保持。
- 英文自然度。
- 关系和语气得体度。
- 教学解释帮助度。
- 表达是否容易说出口。
- 彩排真实感和迁移价值。
- 整体交互流畅度。

每项 1 至 5 分并允许备注；记录输入、模型输出、Skill trace、耗时、模型和版本。自动结果与人工结果均可 CSV/JSON 导出。

### 10.3 用例范围

在现有 120 条资产基础上扩展场景意图、语用风险、彩排、胶囊、复习、安全、跨端和异常用例。多轮用例使用脚本化用户回合自动运行；只有语音环境、真实主观感受、权限/蓝牙/噪声和最终语用品质需要人工执行。

### 10.4 Skill 质量门槛

每个 Skill 都必须有应触发、不应触发、正常结果、边界和恶意输入用例。CI 至少检查目录、frontmatter、Schema、示例和 eval 覆盖。模型对照测试比较无 Skill 与有 Skill 结果；LLM judge 不能代替确定性断言和人工盲评。

## 11. 数据迁移与兼容

- 新模型使用 `contractVersion = 2`。
- 读取现有评测 JSON，缺失新字段时使用安全默认值。
- `/v1/rewrite` 适配旧 `RewriteResponse`，新客户端使用 `/v1/coach`。
- 胶囊、学习者和复习数据文件都带 `schemaVersion`，迁移先复制备份再原子替换。
- iOS 和 Android 导出使用相同字段名和 ISO 8601 时间。

## 12. 验收条件

只有同时满足以下条件才视为交付完成：

- Android Debug APK 在当前 Android 工具链实际构建成功，单元测试通过；能在可用模拟器或真机完成文字与 Mock 冒烟测试。
- iOS 工程文件完整、Sources Build Phase 正确、共享契约测试可在 Windows 执行；明确记录 Mac/Xcode 的最终验证命令和未执行原因。
- 真实 OpenAI-compatible 模型通过 Skill 后端连接测试，并完成至少一条表达、一条润色、一条场景咨询、一段彩排和一个胶囊提案。若用户未提供 Key，则提供可重复执行脚本并只将真实 Provider 验收标记为未执行，绝不伪造通过。
- iOS 与 Android 具备相同的四个一级入口、核心页面、数据字段、错误状态、导出格式和设置选项。
- 全部 14 个 Skill 通过结构验证和各自基础 eval；服务缺 Skill 时拒绝启动。
- 自动与人工评测记录均可查看、评分、清除和导出。
- README、Android 指南、测试指南、Skill 指南、ADR、版本记录和限制说明与实现一致。
- 仓库不存在 API Key、证书、个人账号凭据或原始测试音频。

## 13. 明确不伪装为已完成的事项

- Windows 上不能执行 Xcode 编译、iPhone 签名和 Apple 真机语音测试。
- 没有用户真实 API Key 时不能声称真实 LLM 已通过。
- 系统 ASR 不能提供可靠的音素级发音诊断，也不能保证所有设备离线识别中英混说。
- 没有商业账户系统时不提供跨设备云同步；知识库是本地优先，可手动导入导出。

## 14. 官方技术依据

- Apple Speech：https://developer.apple.com/documentation/speech/
- Apple `SFSpeechRecognizer`：https://developer.apple.com/documentation/speech/sfspeechrecognizer
- Android `SpeechRecognizer`：https://developer.android.com/reference/android/speech/SpeechRecognizer
- Android AGP 8.9 兼容矩阵：https://developer.android.com/build/releases/agp-8-9-0-release-notes
- Jetpack Compose BOM：https://developer.android.com/develop/ui/compose/bom
- FSRS 开源实现：https://github.com/open-spaced-repetition

