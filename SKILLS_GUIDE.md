# 运行时 Skills 设计与维护指南

本项目的 Skill 不是给开发 Codex 临时参考的提示词，而是产品运行时的一部分。后端启动时读取并校验 `server/skills/` 下的全部包，把适用 Skill 的规则交给模型，同时在响应的 `skillTrace` 中留下可观测记录。

## 22 个 Skill

| 环节 | Skill | 解决的问题 |
|---|---|---|
| 路由 | `route-coach-intent` | 自动识别表达、润色、教学、澄清、场景、演练或复习，无需模式开关 |
| 理解 | `understand-mixed-language` | 从中文、英文、中英混输和不完整口语中提取稳定含义 |
| 难度 | `control-learner-level` | 按学习者水平控制词汇、句长、讲解密度和演练难度 |
| 准确 | `preserve-user-meaning` | 检查姓名、数字、日期、否定、条件和承诺强度 |
| 英文 | `coach-english-form` | 生成自然、准确、说得出口的表达并解释高价值语言点 |
| 得体 | `coach-english-pragmatics` | 根据关系、权力距离、渠道、文化和风险调整策略与语气 |
| 成品 | `compose-teaching-response` | 组合稳定的中英双语 UI 字段与朗读片段 |
| 演练 | `direct-scenario-rehearsal` | 管理示范、引导、独立演练和复盘的角色状态 |
| 迁移 | `generate-transfer-practice` | 保留语言功能、改变一个场景变量，验证真正掌握 |
| 学习证据 | `assess-learner-performance` | 只用主动回忆、变式应答和迁移表现判断通过，一次纠正一个最高优先问题 |
| 场景圣经 | `build-scene-bible` | 把胶囊扩成背景、双方目标、初始立场、隐藏事实与结束条件 |
| 角色表演 | `perform-consistent-role` | 让AI以角色而非教练身份回应，维持人物目标、知识边界和语气 |
| 状态更新 | `update-scene-state` | 每轮更新情绪、立场、目标进度、未解冲突和结束状态 |
| 分支识别 | `detect-learning-branch` | 识别语言错误、语用选择或剧情转折是否值得回到该节点重练 |
| 路径分叉 | `fork-conversation-path` | 从父节点建立新路线，禁止覆盖或改写已发生历史 |
| 手册合成 | `synthesize-growing-handbook` | 依据节点来源累积剧情、原话/优化、策略、表达和参考对话 |
| 分支比较 | `compare-branch-outcomes` | 比较不同说法如何改变角色反应与沟通结果，而非只判一句对错 |
| 发音 | `govern-pronunciation-feedback` | 只依据实际可用的转写/音频证据给反馈，避免伪精确打分 |
| 胶囊 | `curate-scenario-capsule` | 提炼并合并自生长沟通手册，始终要求用户确认 |
| 边界 | `guard-communication-boundary` | 阻止欺骗、操纵、危险建议和越界人生咨询 |
| 隐私 | `guard-privacy-and-memory` | 最小化敏感数据，约束记忆、检索和导出 |
| 评测 | `grade-coach-response` | 先做确定性硬检查，再评自然度、语用和教学价值 |

## 一轮请求如何执行

```mermaid
flowchart LR
    A["用户语音或文字"] --> B["系统 ASR / 可编辑草稿"]
    B --> C["路由 + 混输理解"]
    C --> D["意义/隐私/边界预检"]
    D --> E["英文形式 + 关系语用 + 学习者难度"]
    E --> F["场景圣经/角色/状态/分支/学习证据（按需）"]
    F --> G["双语响应组合"]
    G --> H["意义与契约终检"]
    H --> I["气泡、朗读、指标、Skill Trace"]
```

后端不会在每轮无条件调用全部 Skill。基础链路包含路由、理解、难度、意义、隐私、边界、英文、语用、组合和评分；演练、学习证据、迁移、发音、胶囊按意图加入。

## 包结构与修改规则

每个目录必须同时存在：

```text
SKILL.md
references/rules.md
schemas/input.schema.json
schemas/output.schema.json
examples/examples.json
evals/cases.json
agents/openai.yaml
```

修改一个 Skill 时：

1. 先修改 `SKILL.md` 的触发条件和输出合同。
2. 同步更新规则、Schema、正反示例与至少一个回归用例。
3. 运行 `python scripts/validate_project.py` 与 `python -m unittest discover -s server/tests -v`。
4. 若改变 `coach-v2` 字段，同步修改 iOS `Models.swift`、Android `Models.kt`、Mock、后端契约和两端 UI。
5. 不在 Skill 中加入供应商密钥、用户真实隐私或只对单个测试用例生效的答案。

开发直连模式只执行精简的 `direct-contract` Prompt，不等价于完整 Skill 运行时。比较模型或做发布验收时必须选择“Skill 后端”。
