import Combine
import Foundation

enum TheaterSurface { case setup, theater }

@MainActor
final class ConversationViewModel: ObservableObject {
    @Published private(set) var messages: [ConversationMessage] = []
    @Published private(set) var isThinking = false
    @Published private(set) var thinkingStartedAt: Date?
    @Published var tone: RewriteTone = .conversational
    @Published var automaticPlayback: Bool {
        didSet { UserDefaults.standard.set(automaticPlayback, forKey: "coach.automaticPlayback") }
    }
    @Published var automaticVoiceSend: Bool {
        didSet { UserDefaults.standard.set(automaticVoiceSend, forKey: "coach.automaticVoiceSend") }
    }
    @Published var errorMessage: String?
    @Published var pendingCapsule: (source: String, proposal: CapsuleProposal)?
    @Published var autoSavedCapsuleTitle: String?
    private var activeConversationCapsuleID: UUID?
    @Published var rehearsalState: RehearsalUpdate?
    @Published var learningPrompt: String?
    @Published var theaterSurface: TheaterSurface?
    @Published var theaterMode: RehearsalMode = .immersion
    @Published var theaterDefinition: SceneDefinition?
    @Published var theaterCompleted = false

    let speechRecognizer = SpeechRecognizer()
    let player = SpeechPlayer()
    private let configuration: ModelConfiguration
    private let evaluation: EvaluationStore
    private let capsuleStore: CapsuleStore
    private var speechStartedAt: ContinuousClock.Instant?
    private var pendingSpeechSeconds: Double = 0
    private var pendingFinalizationSeconds: Double = 0
    private var learningCapsuleID: UUID?
    private var learningActivity: String?
    private var theaterParentNodeID: UUID?
    private var theaterCurrentNodeID: UUID?
    private var theaterBranchID = "main"

    var activeTheaterCapsule: ScenarioCapsule? {
        guard let learningCapsuleID else { return nil }
        return capsuleStore.capsules.first(where: { $0.id == learningCapsuleID })
    }

    init(configuration: ModelConfiguration, evaluation: EvaluationStore, capsuleStore: CapsuleStore) {
        automaticPlayback = UserDefaults.standard.object(forKey: "coach.automaticPlayback") as? Bool ?? true
        automaticVoiceSend = UserDefaults.standard.object(forKey: "coach.automaticVoiceSend") as? Bool ?? false
        self.configuration = configuration
        self.evaluation = evaluation
        self.capsuleStore = capsuleStore
    }

    func toggleRecording(onTranscriptReady: @escaping (String) -> Void) {
        if speechRecognizer.isRecording {
            Task { await finishSpeech(onTranscriptReady: onTranscriptReady) }
        } else {
            player.stop()
            pendingSpeechSeconds = 0
            pendingFinalizationSeconds = 0
            Task {
                await speechRecognizer.start()
                if speechRecognizer.isRecording { speechStartedAt = .now }
                errorMessage = speechRecognizer.errorMessage
            }
        }
    }

    func sendText(_ text: String) {
        let clean = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty, !isThinking else { return }
        let speechSeconds = pendingSpeechSeconds
        let finalizationSeconds = pendingFinalizationSeconds
        pendingSpeechSeconds = 0
        pendingFinalizationSeconds = 0
        Task { await requestCoach(for: clean, speechSeconds: speechSeconds, finalizationSeconds: finalizationSeconds) }
    }

    func replay(_ response: RewriteResponse) { player.speak(response.spokenSegments) }

    func clearConversation() {
        player.stop()
        messages = []
        errorMessage = nil
        rehearsalState = nil
        activeConversationCapsuleID = nil
        autoSavedCapsuleTitle = nil
        pendingCapsule = nil
        learningCapsuleID = nil
        learningActivity = nil
        learningPrompt = nil
        theaterSurface = nil
    }

    @discardableResult
    func savePendingCapsule() -> ScenarioCapsule? {
        guard let pendingCapsule else { return nil }
        let saved = capsuleStore.save(pendingCapsule.proposal, sourceText: pendingCapsule.source)
        self.pendingCapsule = nil
        return saved
    }

    func dismissPendingCapsule() { pendingCapsule = nil }

    func startPractice(_ capsule: ScenarioCapsule) {
        prepareTheater(capsule)
    }

    func startPractice(_ capsule: ScenarioCapsule, from node: DialogueNode) {
        prepareTheater(capsule, parentNode: node)
    }

    func submitRecall(_ capsule: ScenarioCapsule, answer: String) {
        let clean = answer.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { errorMessage = "请先不看答案，输入或说出你记得的表达。"; return }
        learningCapsuleID = capsule.id; learningActivity = "recall"
        rehearsalState = .init(active: true, stage: "recall", role: "口语教练", goal: capsule.goal,
                               aiTurn: nil, debrief: nil, turn: 0, passed: nil, completed: false,
                               variation: nil, referenceExpression: capsule.expressions.first)
        sendText(clean)
    }

    func prepareRecall(_ capsule: ScenarioCapsule) {
        learningCapsuleID = capsule.id; learningActivity = "recall"
        rehearsalState = .init(active: true, stage: "recall", role: "口语教练", goal: capsule.goal,
                               aiTurn: nil, debrief: nil, turn: 0, passed: nil, completed: false,
                               variation: nil, referenceExpression: capsule.expressions.first)
        learningPrompt = "回忆任务：\(capsule.goal)。先不看答案，用英文说出一句核心表达。"
        messages = []
    }

    func startTransfer(_ capsule: ScenarioCapsule) {
        learningCapsuleID = capsule.id; learningActivity = "transfer"
        rehearsalState = .init(active: true, stage: "transfer", role: "新场景中的对话对象", goal: capsule.goal,
                               aiTurn: nil, debrief: nil, turn: 0, passed: nil, completed: false,
                               variation: "更换关系或沟通渠道", referenceExpression: capsule.expressions.first)
        sendText("请只改变一个变量，为“\(capsule.title)”生成迁移任务。先不要展示参考答案，让我直接回答。")
    }

    func handleSuggestedAction(_ action: String) {
        if let capsule = learningCapsuleID.flatMap({ id in capsuleStore.capsules.first(where: { $0.id == id }) }) {
            if action.contains("迁移") { startTransfer(capsule); return }
            if action.contains("演练") { startPractice(capsule); return }
        }
        sendText(action)
    }

    func confirmRealUse(_ capsule: ScenarioCapsule, note: String) {
        capsuleStore.recordEvidence(capsule.id, activity: "realWorldUse", passed: true,
                                    summary: note.isEmpty ? "用户确认已在真实交流中使用" : note)
    }

    func prepareTheater(_ capsule: ScenarioCapsule, parentNode: DialogueNode? = nil) {
        learningCapsuleID = capsule.id
        learningActivity = "theater"
        theaterDefinition = capsule.effectiveSceneDefinition
        theaterParentNodeID = parentNode?.id
        theaterCurrentNodeID = parentNode?.id
        let parentKey = parentNode.map { String($0.id.uuidString.prefix(6)) } ?? "new"
        theaterBranchID = parentNode == nil && capsule.effectiveNodes.isEmpty ? "main" : "branch-\(parentKey)-\(Int(Date().timeIntervalSince1970))"
        theaterCompleted = false
        theaterSurface = .setup
    }

    func updateTheaterDefinition(_ definition: SceneDefinition) { theaterDefinition = definition }

    func startTheater(_ mode: RehearsalMode) {
        guard let capsule = activeTheaterCapsule else { return }
        let definition = theaterDefinition ?? capsule.effectiveSceneDefinition
        capsuleStore.updateSceneDefinition(capsule.id, definition: definition)
        let parentState = theaterParentNodeID.flatMap { id in capsule.effectiveNodes.first(where: { $0.id == id })?.sceneState }
        theaterMode = mode
        messages = []
        theaterCompleted = false
        rehearsalState = RehearsalUpdate(
            active: true, stage: "theater", role: definition.roleName, goal: definition.userGoal,
            aiTurn: nil, debrief: nil, turn: parentState?.turn ?? 0, passed: nil, completed: false,
            variation: "动态小剧场", referenceExpression: capsule.expressions.first, mode: mode,
            sceneDefinition: definition,
            sceneState: parentState ?? SceneStateSnapshot(emotion: "平静", stance: definition.initialStance, goalProgress: 0, unresolvedConflict: "", turn: 0, status: "continuing"),
            coachFeedback: nil, branchSignal: nil, endingDecision: nil,
            parentNodeId: theaterParentNodeID, branchId: theaterBranchID
        )
        theaterSurface = .theater
        sendText("SCENE_START：开始小剧场《\(capsule.title)》。保持角色设定，先以\(definition.roleName)身份自然开场。")
    }

    func switchTheaterMode(_ mode: RehearsalMode) {
        theaterMode = mode
        rehearsalState?.mode = mode
    }

    func continuePastSoftLimit() {
        guard var state = rehearsalState else { return }
        if var definition = state.sceneDefinition {
            definition.maxTurns = max(definition.maxTurns, (state.turn ?? 8) + 3)
            state.sceneDefinition = definition
            theaterDefinition = definition
        }
        if var snapshot = state.sceneState { snapshot.status = "continuing"; state.sceneState = snapshot }
        state.endingDecision = .init(status: "continuing", reason: "用户选择继续彩排", canRecover: true)
        rehearsalState = state
        theaterCompleted = false
    }

    func endTheater() {
        guard !isThinking else { return }
        if let learningCapsuleID { capsuleStore.markRehearsed(learningCapsuleID) }
        sendText("SCENE_END：用户主动结束。请只根据已发生的对话生成集中复盘和唯一下一任务，不要虚构表现。")
    }

    func markLastNodeForReplay(capsuleID: UUID, nodeID: UUID) {
        capsuleStore.markNodeForReplay(capsuleID, nodeID: nodeID)
    }

    func closeTheater() {
        theaterSurface = nil
        messages = []
        rehearsalState = nil
    }

    func rate(messageID: UUID, rating: Int) {
        evaluation.setRating(recordID: messageID, rating: rating)
    }

    private func finishSpeech(onTranscriptReady: @escaping (String) -> Void) async {
        let speechSeconds = speechStartedAt.map { seconds($0.duration(to: ContinuousClock.now)) } ?? 0
        let finalizationStart = ContinuousClock.now
        let transcript = await speechRecognizer.stopAndFinalize()
        let finalizationSeconds = seconds(finalizationStart.duration(to: ContinuousClock.now))
        speechStartedAt = nil
        guard !transcript.isEmpty else {
            errorMessage = speechRecognizer.errorMessage ?? "没有识别到内容，请再说一次。"
            return
        }
        if automaticVoiceSend {
            await requestCoach(for: transcript, speechSeconds: speechSeconds, finalizationSeconds: finalizationSeconds)
            onTranscriptReady("")
        } else {
            pendingSpeechSeconds = speechSeconds
            pendingFinalizationSeconds = finalizationSeconds
            onTranscriptReady(transcript)
        }
    }

    private func requestCoach(for transcript: String, speechSeconds: Double, finalizationSeconds: Double) async {
        messages.append(.init(role: .user, text: transcript))
        let placeholderID = UUID()
        messages.append(ConversationMessage(id: placeholderID, role: .assistant, text: "", response: nil, status: .sending, createdAt: Date()))
        isThinking = true
        thinkingStartedAt = Date()
        let totalStart = ContinuousClock.now
        let llmStart = ContinuousClock.now
        var intent: CoachIntent?
        var errorType: String?
        var success = false

        do {
            let service = try RewriteServiceFactory.make(configuration)
            let history = messages.dropLast(2).suffix(8).map {
                ChatTurn(role: $0.role.rawValue, content: $0.response?.naturalEnglish ?? $0.text)
            }
            let response = try await service.rewrite(.init(
                transcript: transcript, tone: tone, history: history,
                learnerProfile: capsuleStore.profile,
                relevantCapsules: capsuleStore.relevant(to: transcript),
                rehearsalState: rehearsalState
            ))
            intent = response.intent
            success = true
            rehearsalState = response.rehearsalUpdate
            if learningActivity == "theater", let update = response.rehearsalUpdate {
                if update.passed != nil, let capsuleID = learningCapsuleID,
                   let state = update.sceneState, let roleReply = update.aiTurn, !roleReply.isEmpty {
                    let node = DialogueNode(
                        id: UUID(), parentNodeId: theaterCurrentNodeID, branchId: theaterBranchID,
                        turn: update.turn ?? state.turn, userText: transcript, roleReply: roleReply,
                        sceneState: state, feedback: update.coachFeedback,
                        communicationEffect: update.endingDecision?.reason ?? "",
                        isKeyNode: update.branchSignal?.isKey ?? false,
                        keyReason: update.branchSignal?.reason ?? "", createdAt: Date()
                    )
                    capsuleStore.recordSceneTurn(capsuleID, node: node)
                    theaterCurrentNodeID = node.id
                }
                theaterCompleted = update.completed == true || ["achieved", "userEnded", "safetyEnded", "failed"].contains(update.endingDecision?.status ?? "continuing")
                if let capsuleID = learningCapsuleID {
                    capsuleStore.recordLearningArtifacts(capsuleID, debrief: update.debriefReport, comparison: update.branchComparison, nextTask: update.nextTask)
                }
            }
            if let passed = response.rehearsalUpdate?.passed,
               let capsuleID = learningCapsuleID, let activity = learningActivity {
                let evidenceActivity = activity == "theater" ? "responsePassed" : activity == "rehearsal" ? "responsePassed" : activity == "recall" ? "recallPassed" : activity == "transfer" ? "transferPassed" : activity
                capsuleStore.recordEvidence(capsuleID, activity: evidenceActivity, passed: passed,
                    summary: response.rehearsalUpdate?.debrief ?? (passed ? "完成本次学习任务" : "需要再试一次"),
                    variation: response.rehearsalUpdate?.variation)
                if response.rehearsalUpdate?.completed == true || !passed,
                   let updated = capsuleStore.capsules.first(where: { $0.id == capsuleID }) {
                    let url = configuration.mode == .backend ? URL(string: configuration.normalizedBaseURL) : nil
                    let next = await ReviewSchedulerService(baseURL: url).schedule(updated, rating: passed ? 4 : 1)
                    capsuleStore.updateReview(capsuleID, state: next)
                }
            }
            if response.rehearsalUpdate?.completed == true { learningPrompt = nil }
            if let proposal = response.capsuleProposal {
                let saved = activeConversationCapsuleID.flatMap { capsuleStore.merge($0, proposal: proposal) } ?? capsuleStore.save(proposal, sourceText: transcript)
                activeConversationCapsuleID = saved.id
                autoSavedCapsuleTitle = saved.title
                if let continuity = response.sceneContinuity { capsuleStore.recordSceneContinuity(saved.id, source: transcript, continuity: continuity) }
            }
            replaceMessage(id: placeholderID, with: ConversationMessage(
                id: placeholderID,
                role: .assistant,
                text: response.coachReplyChinese,
                response: response,
                status: .completed,
                createdAt: Date()
            ))
            if automaticPlayback, learningActivity == "theater", let roleReply = response.rehearsalUpdate?.aiTurn, !roleReply.isEmpty {
                player.speak([.init(language: "en-US", text: roleReply)])
            } else if automaticPlayback { player.speak(response.spokenSegments) }
        } catch {
            errorType = String(describing: type(of: error))
            errorMessage = error.localizedDescription
            replaceMessage(id: placeholderID, with: ConversationMessage(
                id: placeholderID,
                role: .assistant,
                text: "回答失败：\(error.localizedDescription)",
                response: nil,
                status: .failed,
                createdAt: Date()
            ))
        }

        let llmSeconds = seconds(llmStart.duration(to: ContinuousClock.now))
        let totalSeconds = seconds(totalStart.duration(to: ContinuousClock.now)) + finalizationSeconds
        evaluation.append(EvaluationRecord(
            id: placeholderID, createdAt: Date(), transcript: transcript, intent: intent,
            speechSeconds: speechSeconds, finalizationSeconds: finalizationSeconds,
            llmSeconds: llmSeconds, totalSeconds: totalSeconds, success: success,
            errorType: errorType, modelMode: configuration.mode.rawValue, userRating: nil
        ))
        isThinking = false
        thinkingStartedAt = nil
    }

    private func replaceMessage(id: UUID, with replacement: ConversationMessage) {
        guard let index = messages.firstIndex(where: { $0.id == id }) else { return }
        messages[index] = replacement
    }

    private func seconds(_ duration: Duration) -> Double {
        // Source: https://developer.apple.com/documentation/swift/continuousclock
        let parts = duration.components
        return Double(parts.seconds) + Double(parts.attoseconds) / 1_000_000_000_000_000_000
    }
}
