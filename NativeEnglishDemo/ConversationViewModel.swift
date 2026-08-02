import Combine
import Foundation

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
    @Published var rehearsalState: RehearsalUpdate?

    let speechRecognizer = SpeechRecognizer()
    let player = SpeechPlayer()
    private let configuration: ModelConfiguration
    private let evaluation: EvaluationStore
    private let capsuleStore: CapsuleStore
    private var speechStartedAt: ContinuousClock.Instant?
    private var pendingSpeechSeconds: Double = 0
    private var pendingFinalizationSeconds: Double = 0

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
        capsuleStore.markRehearsed(capsule.id)
        rehearsalState = .init(active: true, stage: "guided", role: "AI扮演对话对象", goal: capsule.goal, aiTurn: nil, debrief: nil)
        sendText("请和我模拟这个场景：\(capsule.title)。我的目标是：\(capsule.goal)")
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
            if let proposal = response.capsuleProposal { pendingCapsule = (transcript, proposal) }
            replaceMessage(id: placeholderID, with: ConversationMessage(
                id: placeholderID,
                role: .assistant,
                text: response.coachReplyChinese,
                response: response,
                status: .completed,
                createdAt: Date()
            ))
            if automaticPlayback { player.speak(response.spokenSegments) }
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
