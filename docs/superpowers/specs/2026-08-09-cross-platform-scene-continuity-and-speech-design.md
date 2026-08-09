# 跨端场景连续性、教学结构与朗读修复设计

- 日期：2026-08-09
- 范围：语音/文字描述真实沟通场景模块
- 平台：Android、iOS、coach-v2 后端
- 状态：整体方案已获用户确认

## 1. 用户问题

1. Android TTS 初始化完成前的点击被静默丢弃，例句朗读表现为无响应。
2. 用户既在练习如何提问、又要求系统回答问题时，模型内容没有区分“用户问题的地道说法”和“问题的实际答案”。
3. 同一场景中的补充要求和假设分支会触发新胶囊提议，破坏连续剧情。
4. 保存胶囊需要反复确认，增加学习中断。
5. 重点词组和例句缺少独立结构、中文含义与逐项朗读。

## 2. 产品原则

- 一次显式会话对应一个场景胶囊。用户点击“新场景”才关闭边界。
- 模型判断同一场景内的内容类型，不拥有擅自创建第二个胶囊的权力。
- 教学内容必须把“优化用户自己的问法”和“回答用户的请求”分区。
- 朗读是表达卡的基本动作，不依赖整条回复唯一的 `spokenSegments`。
- 自动保存不得保存 API Key 或原始录音，用户始终可以删除胶囊。

## 3. 共享输出合同

coach-v2 保持顶层兼容，新增可选字段：

- `requestExpression`：用户本轮提问或诉求本身的地道英文、中文含义和简短说明；仅在确有教学价值时返回。
- `keyPhrases[]`：`text`、`chinese`、`noteChinese`、`language`。
- `exampleSentences[]`：`english`、`chinese`、`relatedPhrase`。
- `sceneContinuity`：`relation` 取 `sameScene`、`progression`、`branch` 或 `newSceneSuggestion`，并返回理由和可选父节点提示。

旧 `naturalEnglish`、`recommendedExpressions`、`learningPoints`、`examples` 和 `spokenSegments` 继续解析，作为兼容回退。

## 4. 会话与胶囊状态机

1. 新场景会话开始时 `activeConversationCapsuleId` 为空。
2. 首次收到有意义的 `capsuleProposal` 后，客户端自动创建胶囊并保存 ID。
3. 后续响应无论模型是否重复给出 proposal，都合并进当前胶囊，不另建胶囊。
4. `sceneContinuity=branch` 时把假设回答记录为当前胶囊下的分支提示；正式剧场节点仍遵守同父节点分支规则。
5. 用户点击顶部“新场景”时清空对话和 active ID；下一次有效回复才创建新胶囊。
6. 模型若返回 `newSceneSuggestion`，客户端只提示用户可点击“新场景”，不自动拆分。
7. 自动保存后以非阻断提示显示胶囊名称；胶囊列表和详情保留删除与确认。

## 5. 回复信息架构

按以下顺序显示存在的区域：

1. 教练中文摘要。
2. “你的问题可以这样说”：`requestExpression`，含朗读。
3. “你要的表达方案”：每条 `recommendedExpressions` 独立显示英文、中文、语气、理由和朗读。
4. “重点词语”：每个 `keyPhrase` 可点击朗读。
5. “例句”：每条例句独立显示英文、中文和朗读。
6. 兼容旧响应时，从 `naturalEnglish`、`learningPoints.example` 和 `examples` 生成回退展示，但不重复相同英文。

## 6. 朗读可靠性

### Android

- TTS 尚未 ready 时缓存最近一次非空请求；初始化成功后播放。
- 初始化失败、语言缺失或 `speak` 返回错误时，通过可观察错误状态反馈到界面。
- 忽略空字符串，并为每次播放生成唯一 utterance ID。
- 页面按钮直接传入自身英文文本，不依赖整条响应的 `spokenSegments`。

### iOS

- 继续使用 `AVSpeechSynthesizer`。
- 每个请求表达、推荐表达、重点词组和例句都直接传入对应文本。
- 模型设置页显示 `validationMessage`，避免只显示灰色按钮。

## 7. Prompt 与 Skill 管控

- 路由 Skill 明确：在用户点击“新场景”前，问路后的说慢一点、地图指路、愿意/拒绝回答均属于同一场景。
- “if they agree / if they refuse / what if” 等反事实或条件变化优先判为 `branch`。
- 组合回复 Skill 要求区分 request expression 与 requested answer，禁止把两者混为一个列表。
- 胶囊 Skill 只更新当前胶囊；模型不得通过轻微目标变化要求客户端创建新胶囊。

## 8. 测试与验收

新增至少以下自动/合同用例：

1. Android TTS 初始化前点击会在 ready 后播放。
2. TTS 初始化失败和英文语言不可用产生可见错误。
3. 混合意图响应同时含 requestExpression 和推荐答案，UI 标签不混淆。
4. 问路后要求慢说、地图指路判为 progression，不创建新胶囊。
5. 愿意回答/拒绝回答判为同胶囊 branch。
6. 连续回复只创建一个胶囊并持续合并。
7. 点击“新场景”后下一次回复创建新胶囊。
8. 重点词组和例句都有中文含义及独立朗读入口。
9. Android 单元测试、`assembleDebug`、后端测试和静态跨端校验通过。
10. iOS 在 Windows 做合同和源代码校验，最终编译仍需 Mac/Xcode。

## 9. Android 模拟器测试

- 使用 Android Studio Device Manager 启动 API 35 Google APIs/Google Play 镜像。
- APK 可通过 Android Studio 运行按钮或 `adb install -r` 覆盖安装。
- 开发直连可访问 HTTPS 公网模型服务。
- 本机 Skill 后端在模拟器内使用 `http://10.0.2.2:8787`。

## 10. 非目标

- 本次不实现云同步、多人共享或原始音频存储。
- 不由客户端用关键词完全替代 LLM 的剧情分支判断；客户端只强制会话胶囊边界。
- 不声称 Windows 静态检查等价于 iOS 真机验收。
