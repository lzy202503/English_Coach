import Foundation

protocol RewriteServing {
    func rewrite(_ request: RewriteRequest) async throws -> RewriteResponse
}

enum RewriteServiceFactory {
    @MainActor
    static func make(_ configuration: ModelConfiguration) throws -> any RewriteServing {
        if let message = configuration.validationMessage { throw RewriteServiceError.configuration(message) }
        switch configuration.mode {
        case .mock:
            return MockRewriteService()
        case .backend:
            guard let url = URL(string: configuration.normalizedBaseURL) else { throw RewriteServiceError.invalidURL }
            return BackendRewriteService(baseURL: url)
        case .direct:
            guard let url = URL(string: configuration.normalizedBaseURL) else { throw RewriteServiceError.invalidURL }
            return DirectLLMRewriteService(
                baseURL: url,
                apiKey: configuration.normalizedAPIKey,
                model: configuration.model
            )
        }
    }
}

enum RewriteServiceError: LocalizedError {
    case invalidURL, configuration(String), provider(String), malformedOutput
    var errorDescription: String? {
        switch self {
        case .invalidURL: return "API URL 无效。"
        case .configuration(let message): return message
        case .provider(let message): return "模型服务错误：\(message)"
        case .malformedOutput: return "模型返回格式无法解析，请确认模型支持标准 Chat Completions。"
        }
    }
}

struct MockRewriteService: RewriteServing {
    func rewrite(_ request: RewriteRequest) async throws -> RewriteResponse {
        try await Task.sleep(for: .milliseconds(450))
        let source = request.transcript
        if let state = request.rehearsalState, state.active {
            let isSetup = source.contains("开始五轮") || source.contains("开始小剧场") || source.contains("SCENE_START") || source.contains("生成迁移任务")
            let userEnded = source.contains("SCENE_END")
            let passed: Bool? = isSetup || userEnded ? nil : source.split(whereSeparator: { !$0.isLetter }).filter { $0.first?.isASCII == true }.count >= 4
            let nextTurn = passed == true ? (state.turn ?? 0) + 1 : (state.turn ?? 0)
            let lower = source.lowercased()
            let commanding = ["you must", "stop now", "have to stop"].contains(where: lower.contains)
            let supportive = ["worried", "care about", "together", "help you", "consider"].contains(where: lower.contains)
            let formIssue = lower.contains("i very worry") || lower.contains("i am worried about your health")
            let polishedSource = formIssue ? "Dad, I'm really worried about your health." : source
            let scene = state.sceneDefinition ?? SceneDefinition(background: "一次私下的家庭谈话", roleName: "爸爸", relationship: "成年子女与父亲", userGoal: state.goal, roleGoal: "维护自主决定权", initialStance: "暂不接受，但愿意听完", hiddenFacts: [], maxTurns: 8)
            let previous = state.sceneState ?? SceneStateSnapshot(emotion: "平静", stance: scene.initialStance, goalProgress: 0, unresolvedConflict: "是否愿意采取戒烟行动", turn: state.turn ?? 0, status: "continuing")
            let progress = isSetup || passed == false ? previous.goalProgress : min(100, previous.goalProgress + (supportive ? 30 : 12))
            let status = userEnded ? "userEnded" : nextTurn >= 5 && progress >= 75 ? "achieved" : nextTurn >= scene.maxTurns ? "softLimit" : "continuing"
            let completed = userEnded || (passed == true && (["recall", "transfer"].contains(state.stage) || status == "achieved"))
            let variation = state.stage == "recall" ? nil : ["对方先不接受", "对方追问原因", "对方误解了你的意思", "对方提出新的条件", "对方要求一个可执行的下一步"][min(max(nextTurn - 1, 0), 4)]
            let roleReply: String? = isSetup ? "You said you wanted to talk about my smoking. What's on your mind?"
                : userEnded ? nil
                : state.stage == "recall" ? nil
                : commanding ? "I know you mean well, but don't tell me what I have to do."
                : status == "achieved" ? "All right. I can't promise it'll be easy, but I'll talk to a doctor and make a plan."
                : nextTurn <= 1 ? "I know you’re worried, but quitting isn't as easy as you think."
                : supportive ? "What kind of help do you think would actually make a difference?"
                : "Do you mean you want me to stop immediately?"
            let feedback: CoachTurnFeedback? = isSetup || userEnded ? nil : .init(
                original: source,
                improved: commanding || passed == false ? "Dad, I'm really worried about your health. Would you consider quitting smoking?" : polishedSource,
                category: commanding ? "语气" : passed == false ? "表达完整性" : formIssue ? "自然度与搭配" : "自然度",
                explanationChinese: commanding ? "用 Would you consider…? 给对方回应空间，减少命令感。" : passed == false ? "先用完整英文保留核心意图。" : formIssue ? "口语里更常用 I'm worried；加 really 自然强化关心，health 是名词，healthy 是形容词。" : "这轮表达清楚，继续根据对方回应推进。",
                priority: commanding || passed == false || formIssue ? "high" : "normal"
            )
            let isKey = !isSetup && !userEnded && (commanding || passed == false || [1, 2].contains(nextTurn))
            let previousTurns = state.pathContext?.recentTurns ?? []
            let previousLearnerLine = previousTurns.last(where: { $0.hasPrefix("Learner: ") })?.replacingOccurrences(of: "Learner: ", with: "")
            let evidenceLine = userEnded ? (previousLearnerLine ?? "尚无有效用户回答") : polishedSource
            let nextTask = completed ? NextLearningTask(type: isKey ? "branchReplay" : "singleVariableTransfer", prompt: isKey ? "回到关键节点，换一种表达重新回答。" : "只改变一个外部条件，再完成相同沟通目标。", reason: "检验表达是否能在变化中独立调用。", sourceNodeId: state.parentNodeId?.uuidString) : nil
            let debriefReport = completed ? DebriefReport(
                outcome: status == "achieved" ? "形成下一步" : status == "userEnded" ? "用户主动结束" : "暂未解决",
                outcomeReason: status == "achieved" ? "连续回应变化后形成了可执行下一步。" : status == "userEnded" ? "用户选择在当前节点结束，复盘只引用已发生的对话。" : "达到八轮软上限，核心分歧仍未解决。",
                whatWorked: ["持续回应对方的新信息", "保持关心而非指责"], bestLine: evidenceLine,
                bestLineNodeId: state.parentNodeId?.uuidString, priorityCorrection: feedback?.category ?? "保持连续回应",
                improvedLine: feedback?.improved ?? evidenceLine, explanationChinese: feedback?.explanationChinese ?? "继续用具体、可协商的下一步推动沟通。",
                recommendedNodeId: state.parentNodeId?.uuidString, nextTask: nextTask,
                referenceDialogue: previousTurns + (userEnded ? [] : ["Learner: \(source)", "Role: \(roleReply ?? "")"])
            ) : nil
            let newTurns = isSetup || userEnded ? [] : ["Learner: \(source)", "Role: \(roleReply ?? "")"]
            let pathContext = PathContext(summary: state.pathContext?.summary ?? "围绕“\(scene.userGoal)”进行真实沟通彩排。", establishedFacts: state.pathContext?.establishedFacts ?? [scene.background], revealedFacts: state.pathContext?.revealedFacts ?? [], userCommitments: state.pathContext?.userCommitments ?? [], roleCommitments: status == "achieved" ? ["愿意讨论下一步"] : (state.pathContext?.roleCommitments ?? []), unresolvedIssues: status == "continuing" ? ["如何形成可执行下一步"] : [], recentTurns: Array((previousTurns + newTurns).suffix(10)), immutableConstraints: state.pathContext?.immutableConstraints ?? [scene.relationship, scene.roleGoal])
            return RewriteResponse(intent: .practice,
                coachReplyChinese: isSetup ? "小剧场已经开始。角色会根据你的回答自然推进剧情。" : (passed == true ? "你表达了核心意图，而且语气可以用于这个场景。" : "目前还不能确认你能独立表达。请用一句完整英文保留核心意图，再试一次。"),
                originalText: source, naturalEnglish: nil, alternative: nil, naturalnessPoints: [], examples: [],
                spokenSegments: [], needsClarification: false, suggestedActions: completed ? ["练习迁移"] : ["继续回应"],
                contractVersion: 2, routeConfidence: 0.98,
                rehearsalUpdate: .init(active: !completed, stage: state.stage, role: state.role, goal: state.goal,
                    aiTurn: roleReply,
                    debrief: isSetup ? nil : (passed == true ? "核心意图和语气可用。" : "请用完整英文再表达一次。"),
                    turn: nextTurn, passed: passed, completed: completed, variation: variation,
                    referenceExpression: state.referenceExpression, mode: state.mode ?? .immersion,
                    sceneDefinition: scene,
                    sceneState: .init(emotion: commanding ? "防御" : supportive ? "愿意继续谈" : previous.emotion,
                        stance: commanding ? "更抗拒" : progress >= 45 ? "开始考虑" : previous.stance,
                        goalProgress: progress, unresolvedConflict: progress < 75 ? "如何把关心转化为可执行的戒烟计划" : "",
                        turn: nextTurn, status: status),
                    coachFeedback: feedback,
                    branchSignal: .init(isKey: isKey, reason: isKey ? "这一选择明显改变了角色态度，适合从这里尝试另一种回应。" : "", suggestedAlternatives: isKey ? ["先表达担心", "提出一起寻找帮助"] : []),
                    endingDecision: .init(status: status, reason: status == "achieved" ? "沟通目标已形成可执行承诺" : status == "userEnded" ? "用户主动结束，已按真实回合生成复盘" : status == "softLimit" ? "达到八轮软上限，可继续或结束复盘" : "冲突仍可继续推进", canRecover: false),
                    parentNodeId: state.parentNodeId, branchId: state.branchId ?? "main", pathContext: pathContext,
                    debriefReport: debriefReport, branchComparison: nil, nextTask: nextTask),
                skillTrace: [.init(name: "assess-learner-performance", version: "local-mock", status: "applied")],
                metrics: .init(providerMs: 0, totalMs: 450, model: "mock", inputTokens: nil, outputTokens: nil),
                warnings: ["这是 Mock 返回，仅验证学习链路。"])
        }
        if source.contains("区别") || source.contains("为什么") {
            return RewriteResponse(
                intent: .teach,
                coachReplyChinese: "这里更自然的关键是使用英语里的固定搭配，而不是逐字翻译。",
                originalText: source,
                naturalEnglish: nil,
                alternative: nil,
                naturalnessPoints: [],
                examples: ["Sorry, I’m running a little late."],
                spokenSegments: [.init(language: "en-US", text: "Sorry, I’m running a little late.")],
                needsClarification: false,
                suggestedActions: ["给我更多例句", "让我练习"]
            )
        }
        let scenario = ["怎么", "如何", "劝", "拒绝", "老板", "客户", "问路", "路线", "地图", "politeness"].contains { source.localizedCaseInsensitiveContains($0) }
        let smoking = scenario && (source.contains("烟") || source.localizedCaseInsensitiveContains("smok"))
        let natural = smoking ? "Dad, I’m really worried about your health. Would you consider quitting smoking?" : scenario
            ? "I understand your concern, and I’d like to find an option that works for both of us."
            : "I think this proposal could work, but we still need to consider the budget."
        let expressions = smoking ? [natural, "Dad, I care about you a lot. Would you be open to getting some help to quit?", "Dad, please stop smoking. I’m seriously worried about your health."] : [natural]
        let points: [NaturalnessPoint] = smoking ? [
            .init(part: "Would you consider…?", explanationChinese: "把命令改成可商量的请求。"),
            .init(part: "quit smoking vs smoke less", explanationChinese: "quit smoking 是戒烟；smoke less 只是少抽。"),
            .init(part: "I’m worried about your health", explanationChinese: "先说明关心的原因，让请求不像指责。")
        ] : [.init(part: "works for both of us", explanationChinese: "强调共同解决问题，比单方面要求更得体。")]
        let recommendations: [RecommendedExpression] = smoking ? [
            .init(english: expressions[0], chinese: "先关心再请求", register: "温和推荐", rationaleChinese: "Would you consider…? 给对方回应空间。"),
            .init(english: expressions[1], chinese: "强调支持", register: "更温暖、协作", rationaleChinese: "be open to… 把重点从责备转为支持。"),
            .init(english: expressions[2], chinese: "明确要求停止", register: "更直接、坚定", rationaleChinese: "please stop 是清楚的直接请求。")
        ] : [.init(english: natural, chinese: "推荐表达", register: "自然、得体", rationaleChinese: "保留原意并照顾关系。")]
        return RewriteResponse(
            intent: scenario ? .scenario : .express,
            coachReplyChinese: smoking ? "最推荐先用“I’m worried about your health”表达关心，再用“Would you consider…?”提出请求。下面三个版本分别适合温和、协作和坚定的语气。" : scenario ? "这个场景需要兼顾内容和关系：先认可对方，再提出诉求。" : "你的意思很清楚。下面这个版本在语气和搭配上更自然。",
            originalText: source,
            naturalEnglish: natural,
            alternative: "This proposal looks workable, although we should take the budget into account.",
            naturalnessPoints: points,
            examples: ["This plan could work with a few changes."],
            spokenSegments: [.init(language: "en-US", text: natural)],
            needsClarification: false,
            suggestedActions: scenario ? ["开始实战演练", "保存为场景胶囊"] : ["更口语", "更礼貌", "详细解释"],
            contractVersion: 2,
            routeConfidence: 0.93,
            scenarioFrame: .init(goal: scenario ? "得体表达真实诉求" : "自然表达", relationship: "根据用户描述", channel: "spoken", tone: request.tone.rawValue, risk: scenario ? "medium" : "low"),
            recommendedExpressions: recommendations,
            learningPoints: [.init(title: "沟通顺序", explanationChinese: "先认可，再提出诉求。", example: natural)],
            capsuleProposal: scenario ? .init(title: smoking ? "温和劝爸爸戒烟" : "兼顾双方的沟通", summary: smoking ? "用关心开场，并根据需要选择温和或坚定的戒烟请求。" : "先认可对方，再提出共同寻找方案。", category: "真实沟通", relationship: smoking ? "成年子女与父亲" : "根据用户描述", goal: smoking ? "温和劝说并保持尊重" : "得体表达诉求", expressions: expressions, learningPoints: smoking ? ["Would you consider…? 表示温和请求", "quit smoking 是戒烟；smoke less 是少抽", "be open to… 给对方回应空间"] : ["I understand your concern", "works for both of us"], strategy: smoking ? "关心 → 明确顾虑 → 可商量的请求" : "认可 → 诉求 → 共同方案", tags: ["沟通", "协商"], requiresConfirmation: true) : nil,
            skillTrace: [.init(name: "mock-skill-runtime", version: "local", status: "applied")],
            metrics: .init(providerMs: 0, totalMs: 450, model: "mock", inputTokens: nil, outputTokens: nil),
            warnings: ["这是 Mock 返回。"],
            requestExpression: source.range(of: "[A-Za-z]", options: .regularExpression) == nil ? nil : .init(english: source, chinese: "你本轮提出的问题", explanationChinese: "这是向英语教练提问时更清楚的说法。"),
            keyPhrases: [.init(text: smoking ? "Would you consider…?" : "works for both of us", chinese: smoking ? "你是否愿意考虑……？" : "对双方都合适", noteChinese: "适合口语中直接复用。", language: "en-US")],
            exampleSentences: [.init(english: natural, chinese: smoking ? "爸爸，我真的很担心你的健康。你愿意考虑戒烟吗？" : "我理解你的顾虑，也想找一个对双方都合适的方案。", relatedPhrase: smoking ? "Would you consider…?" : "works for both of us")],
            sceneContinuity: .init(relation: request.history.isEmpty ? "sameScene" : "progression", reasonChinese: "用户仍在延续当前沟通任务。", parentNodeHint: nil)
        )
    }
}

struct BackendRewriteService: RewriteServing {
    let baseURL: URL
    func rewrite(_ payload: RewriteRequest) async throws -> RewriteResponse {
        let endpoint = baseURL.path.hasSuffix("/v1") ? baseURL.appendingPathComponent("coach") : baseURL.appendingPathComponent("v1/coach")
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(payload)
        request.timeoutInterval = 30
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode) else {
            throw URLError(.badServerResponse)
        }
        return try JSONDecoder().decode(RewriteResponse.self, from: data)
    }
}

struct DirectLLMRewriteService: RewriteServing {
    let baseURL: URL
    let apiKey: String
    let model: String

    func rewrite(_ payload: RewriteRequest) async throws -> RewriteResponse {
        let history = payload.history.suffix(8).map { "\($0.role): \($0.content)" }.joined(separator: "\n")
        let prompt = """
        You are a bilingual AI spoken-English coach for native Chinese speakers.
        The user may speak Chinese, English, or mix both. Infer the intent without requiring a mode switch.

        Choose exactly one intent:
        - express: turn the user's meaning into natural English.
        - polish: improve English the user already attempted.
        - teach: answer a vocabulary, grammar, usage, or naturalness question.
        - clarify: ask one concise Chinese question only when essential information is missing.
        - practice: continue a speaking practice interaction.
        - scenario: recommend appropriate English from a described real-life scene.
        - review: retrieve and transfer a previously learned expression.

        Requirements:
        1. Preserve meaning, names, numbers, dates, commitments, and technical terms. Never invent facts.
        2. Use Chinese for coaching explanations and English for target expressions/examples.
        3. For express or polish, explain 1-3 specific words, collocations, word orders, or sentence patterns that make the result natural.
        4. If the user's English is already natural, say so; do not force unnecessary changes.
        5. spokenSegments contains only content worth reading aloud. Use en-US for English and zh-CN for a necessary Chinese clarification.
        6. Keep the response concise and useful for speaking practice.
        7. Return JSON only, with every field present.

        JSON contractVersion 2 requires every field:
        {
          "contractVersion":2,
          "intent":"express|polish|teach|clarify|scenario|practice|review",
          "routeConfidence":0.9,
          "coachReplyChinese":"string",
          "originalText":"string",
          "naturalEnglish":"string or null",
          "alternative":"string or null",
          "naturalnessPoints":[{"part":"string","explanationChinese":"string"}],
          "examples":["string"],
          "spokenSegments":[{"language":"en-US or zh-CN","text":"string"}],
          "needsClarification":false,
          "suggestedActions":["string"],
          "scenarioFrame":{"goal":"string","relationship":"string","channel":"string","tone":"string","risk":"string"},
          "recommendedExpressions":[{"english":"string","chinese":"string","register":"string","rationaleChinese":"string"}],
          "learningPoints":[{"title":"string","explanationChinese":"string","example":"string"}],
          "rehearsalUpdate":null,
          "capsuleProposal":null,
          "skillTrace":[{"name":"direct-contract","version":"2","status":"applied"}],
          "metrics":{"providerMs":null,"totalMs":null,"model":"string","inputTokens":null,"outputTokens":null},
          "warnings":["开发直连未使用完整Skill后端"],
          "requestExpression":{"english":"string","chinese":"string","explanationChinese":"string"},
          "keyPhrases":[{"text":"string","chinese":"string","noteChinese":"string","language":"en-US"}],
          "exampleSentences":[{"english":"string","chinese":"string","relatedPhrase":"string"}],
          "sceneContinuity":{"relation":"sameScene|progression|branch|newSceneSuggestion","reasonChinese":"string","parentNodeHint":null}
        }

        Separate the learner's own question wording in requestExpression from the requested answer in recommendedExpressions.
        Until the user explicitly starts a new conversation, slow speech/map help are progression and agree/refuse hypotheticals are branch, never a new capsule.

        Recent context:
        \(history.isEmpty ? "(none)" : history)

        Requested tone: \(payload.tone.rawValue)
        Current user input: \(payload.transcript)
        Active learning state: \(payload.rehearsalState.map { "activity=\($0.stage), mode=\($0.mode?.rawValue ?? "immersion"), turn=\($0.turn ?? 0), goal=\($0.goal), variation=\($0.variation ?? "none"), branch=\($0.branchId ?? "main"), scene=\(String(describing: $0.sceneDefinition)), state=\(String(describing: $0.sceneState))" } ?? "none")

        When Active learning state is not none, evaluate observable learner performance. In rehearsalUpdate also return
        turn, passed (null for an AI setup command), completed, variation, referenceExpression, mode,
        sceneDefinition, sceneState, coachFeedback, branchSignal, endingDecision, parentNodeId, and branchId.
        Put only the in-character response in aiTurn; never mix teaching into role reply. Never award
        progress for viewing, copying, time spent, or self-rating. Give at most one highest-priority correction.
        """
        return try await perform(prompt: prompt, includeResponseFormat: true)
    }

    private func perform(prompt: String, includeResponseFormat: Bool) async throws -> RewriteResponse {
        let body = ChatRequest(
            model: model,
            messages: [.init(role: "user", content: prompt)],
            temperature: 0.2,
            responseFormat: includeResponseFormat ? .init(type: "json_object") : nil
        )
        let endpoint = baseURL.path.hasSuffix("/chat/completions")
            ? baseURL
            : baseURL.appendingPathComponent("chat/completions")
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue("Bearer \(apiKey)", forHTTPHeaderField: "Authorization")
        request.httpBody = try JSONEncoder().encode(body)
        request.timeoutInterval = 30

        // Source: https://developer.apple.com/documentation/foundation/urlsession/data(for:)
        let (data, response) = try await URLSession.shared.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw URLError(.badServerResponse) }
        if http.statusCode == 400 && includeResponseFormat {
            return try await perform(prompt: prompt, includeResponseFormat: false)
        }
        guard (200..<300).contains(http.statusCode) else {
            let provider = try? JSONDecoder().decode(ProviderErrorEnvelope.self, from: data).error.message
            throw RewriteServiceError.provider(provider ?? "HTTP \(http.statusCode)")
        }
        let envelope = try JSONDecoder().decode(ChatResponse.self, from: data)
        guard let content = envelope.choices.first?.message.content, let output = decodeOutput(content) else {
            throw RewriteServiceError.malformedOutput
        }
        return output
    }

    private func decodeOutput(_ content: String) -> RewriteResponse? {
        if let data = content.data(using: .utf8),
           let output = try? JSONDecoder().decode(RewriteResponse.self, from: data) { return output }
        guard let start = content.firstIndex(of: "{"), let end = content.lastIndex(of: "}"), start <= end,
              let data = String(content[start...end]).data(using: .utf8) else { return nil }
        return try? JSONDecoder().decode(RewriteResponse.self, from: data)
    }
}

struct ReviewSchedulerService {
    let baseURL: URL?

    func schedule(_ capsule: ScenarioCapsule, rating: Int) async -> CapsuleReviewState {
        guard let baseURL else { return fallback(capsule.review, rating: rating) }
        let endpoint = baseURL.path.hasSuffix("/v1") ? baseURL.appendingPathComponent("review/schedule") : baseURL.appendingPathComponent("v1/review/schedule")
        var body: [String: Any] = ["rating": rating, "reviewCount": capsule.review.reviewCount]
        if let cardJSON = capsule.review.cardJSON,
           let data = cardJSON.data(using: .utf8),
           let object = try? JSONSerialization.jsonObject(with: data) { body["cardJson"] = object }
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try? JSONSerialization.data(withJSONObject: body)
        request.timeoutInterval = 20
        guard let (data, response) = try? await URLSession.shared.data(for: request),
              let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
              let object = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let dueText = object["due"] as? String,
              let due = ISO8601DateFormatter().date(from: dueText) else {
            return fallback(capsule.review, rating: rating)
        }
        let cardText = (object["cardJson"] as? [String: Any]).flatMap { try? JSONSerialization.data(withJSONObject: $0) }.flatMap { String(data: $0, encoding: .utf8) }
        return .init(due: due, reviewCount: capsule.review.reviewCount + 1, lastRating: rating, cardJSON: cardText)
    }

    private func fallback(_ state: CapsuleReviewState, rating: Int) -> CapsuleReviewState {
        let base = [1, 2, 4, 7][min(4, max(1, rating)) - 1]
        let multiplier = 1 << min(4, state.reviewCount)
        return .init(due: Calendar.current.date(byAdding: .day, value: base * multiplier, to: Date()) ?? Date().addingTimeInterval(86_400), reviewCount: state.reviewCount + 1, lastRating: rating, cardJSON: state.cardJSON)
    }
}

private struct ChatRequest: Encodable {
    struct Message: Encodable { let role: String; let content: String }
    struct ResponseFormat: Encodable { let type: String }
    let model: String
    let messages: [Message]
    let temperature: Double
    let responseFormat: ResponseFormat?
    enum CodingKeys: String, CodingKey { case model, messages, temperature; case responseFormat = "response_format" }
}

private struct ChatResponse: Decodable {
    struct Choice: Decodable { struct Message: Decodable { let content: String }; let message: Message }
    let choices: [Choice]
}

private struct ProviderErrorEnvelope: Decodable {
    struct ProviderError: Decodable { let message: String }
    let error: ProviderError
}
