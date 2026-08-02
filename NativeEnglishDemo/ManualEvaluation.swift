import Combine
import Foundation

struct ManualEvaluationRecord: Codable, Identifiable {
    let id: UUID
    let runId: UUID
    let caseId: String
    let category: String
    let title: String
    let priority: String
    let inputMode: String
    let expectedInput: String
    let environment: String
    let network: String
    let expectedBehavior: String
    let hardFailureIf: String
    let startedAt: Date
    let completedAt: Date
    let observedTranscript: String
    let actualIntent: String?
    let actualEnglish: String?
    let coachReplyChinese: String?
    let speechSeconds: Double
    let finalizationSeconds: Double
    let llmSeconds: Double
    let totalSeconds: Double
    let asrAccuracyScore: Int?
    let meaningScore: Int?
    let naturalnessScore: Int?
    let explanationScore: Int?
    let interactionScore: Int
    let passed: Bool
    let notes: String
    let error: String?
    let modelMode: String
}

struct PendingManualEvaluation: Identifiable {
    let id = UUID()
    let testCase: AutomatedTestCase
    let startedAt: Date
    let transcript: String
    let response: RewriteResponse?
    let speechSeconds: Double
    let finalizationSeconds: Double
    let llmSeconds: Double
    let totalSeconds: Double
    let error: String?
}

@MainActor
final class ManualEvaluationRunner: ObservableObject {
    @Published private(set) var cases: [AutomatedTestCase] = []
    @Published private(set) var records: [ManualEvaluationRecord] = []
    @Published var selectedCaseID: String?
    @Published var transcriptDraft = ""
    @Published private(set) var response: RewriteResponse?
    @Published private(set) var isRequesting = false
    @Published var pendingEvaluation: PendingManualEvaluation?
    @Published var errorMessage: String?

    let speechRecognizer = SpeechRecognizer()
    private let configuration: ModelConfiguration
    private let storageURL: URL
    private let runId = UUID()
    private var speechStartedAt: ContinuousClock.Instant?
    private var pendingSpeechSeconds = 0.0
    private var pendingFinalizationSeconds = 0.0

    init(configuration: ModelConfiguration) {
        self.configuration = configuration
        // Source: https://developer.apple.com/documentation/foundation/filemanager/urls(for:in:)
        let directory = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("NativeEnglishDemo", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        storageURL = directory.appendingPathComponent("manual-evaluation-records.json")
        loadSuite()
        loadRecords()
    }

    var selectedCase: AutomatedTestCase? { cases.first { $0.caseId == selectedCaseID } }
    var completedCaseIDs: Set<String> { Set(records.map(\.caseId)) }
    var progress: Double {
        guard !cases.isEmpty else { return 0 }
        return Double(Set(records.map(\.caseId)).count) / Double(cases.count)
    }

    func select(_ testCase: AutomatedTestCase) {
        selectedCaseID = testCase.caseId
        transcriptDraft = (testCase.inputMode.contains("系统") || testCase.inputMode.contains("语音")) ? "" : testCase.input
        response = nil
        errorMessage = nil
        pendingSpeechSeconds = 0
        pendingFinalizationSeconds = 0
    }

    func toggleRecording() {
        if speechRecognizer.isRecording {
            Task { await stopRecording() }
        } else {
            transcriptDraft = ""
            Task {
                await speechRecognizer.start()
                if speechRecognizer.isRecording { speechStartedAt = ContinuousClock.now }
                errorMessage = speechRecognizer.errorMessage
            }
        }
    }

    func updateLiveTranscript(_ value: String) {
        if speechRecognizer.isRecording { transcriptDraft = value }
    }

    func runModel() {
        guard let testCase = selectedCase, !isRequesting else { return }
        let clean = transcriptDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { errorMessage = "请先录音或输入实际内容。"; return }
        Task { await requestModel(for: testCase, transcript: clean) }
    }

    func evaluateWithoutModel() {
        guard let testCase = selectedCase else { return }
        pendingEvaluation = PendingManualEvaluation(testCase: testCase, startedAt: Date(), transcript: transcriptDraft,
            response: nil, speechSeconds: pendingSpeechSeconds, finalizationSeconds: pendingFinalizationSeconds,
            llmSeconds: 0, totalSeconds: pendingSpeechSeconds + pendingFinalizationSeconds, error: nil)
    }

    func saveEvaluation(_ pending: PendingManualEvaluation, asrScore: Int?, meaningScore: Int?,
                        naturalnessScore: Int?, explanationScore: Int?, interactionScore: Int,
                        passed: Bool, notes: String) {
        let testCase = pending.testCase
        records.append(ManualEvaluationRecord(id: UUID(), runId: runId, caseId: testCase.caseId,
            category: testCase.category, title: testCase.title, priority: testCase.priority,
            inputMode: testCase.inputMode, expectedInput: testCase.input,
            environment: testCase.environment, network: testCase.network,
            expectedBehavior: testCase.expectedBehavior, hardFailureIf: testCase.hardFailureIf,
            startedAt: pending.startedAt, completedAt: Date(), observedTranscript: pending.transcript,
            actualIntent: pending.response?.intent.rawValue, actualEnglish: pending.response?.naturalEnglish,
            coachReplyChinese: pending.response?.coachReplyChinese, speechSeconds: pending.speechSeconds,
            finalizationSeconds: pending.finalizationSeconds, llmSeconds: pending.llmSeconds,
            totalSeconds: pending.totalSeconds, asrAccuracyScore: asrScore, meaningScore: meaningScore,
            naturalnessScore: naturalnessScore, explanationScore: explanationScore,
            interactionScore: interactionScore, passed: passed, notes: notes, error: pending.error,
            modelMode: configuration.mode.rawValue))
        persist()
        pendingEvaluation = nil
    }

    func deleteRecords(at offsets: IndexSet) {
        for index in offsets.sorted(by: >) { records.remove(at: index) }
        persist()
    }

    func discardPendingEvaluation() { pendingEvaluation = nil }

    func exportJSON() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-manual-evaluation.json")
        try encoder.encode(records).write(to: url, options: .atomic)
        return url
    }

    func exportCSV() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-manual-evaluation.csv")
        let header = "case_id,category,title,priority,input_mode,passed,asr_score,meaning_score,naturalness_score,explanation_score,interaction_score,speech_seconds,finalization_seconds,llm_seconds,total_seconds,environment,network,expected_behavior,hard_failure_if,expected_input,observed_transcript,actual_intent,actual_english,coach_reply_chinese,notes,error,model_mode,completed_at"
        let rows = records.map { record in
            [record.caseId, record.category, record.title, record.priority, record.inputMode, String(record.passed),
             optional(record.asrAccuracyScore), optional(record.meaningScore), optional(record.naturalnessScore),
             optional(record.explanationScore), String(record.interactionScore), format(record.speechSeconds),
             format(record.finalizationSeconds), format(record.llmSeconds), format(record.totalSeconds),
             record.environment, record.network, record.expectedBehavior, record.hardFailureIf, record.expectedInput,
             record.observedTranscript, record.actualIntent ?? "", record.actualEnglish ?? "",
             record.coachReplyChinese ?? "", record.notes, record.error ?? "", record.modelMode,
             ISO8601DateFormatter().string(from: record.completedAt)].map(csvEscape).joined(separator: ",")
        }
        try ([header] + rows).joined(separator: "\n").data(using: .utf8)?.write(to: url, options: .atomic)
        return url
    }

    private func stopRecording() async {
        let speechSeconds = speechStartedAt.map { seconds($0.duration(to: ContinuousClock.now)) } ?? 0
        let finalizationStart = ContinuousClock.now
        let transcript = await speechRecognizer.stopAndFinalize()
        pendingSpeechSeconds = speechSeconds
        pendingFinalizationSeconds = seconds(finalizationStart.duration(to: ContinuousClock.now))
        speechStartedAt = nil
        if !transcript.isEmpty { transcriptDraft = transcript }
        errorMessage = speechRecognizer.errorMessage
    }

    private func requestModel(for testCase: AutomatedTestCase, transcript: String) async {
        isRequesting = true
        response = nil
        errorMessage = nil
        let startedAt = Date()
        let totalStart = ContinuousClock.now
        let llmStart = ContinuousClock.now
        do {
            let service = try RewriteServiceFactory.make(configuration)
            let history = testCase.context == "无" ? [] : [ChatTurn(role: "user", content: "前置上下文：\(testCase.context)")]
            let result = try await service.rewrite(.init(transcript: transcript, tone: .conversational, history: history))
            let llmSeconds = seconds(llmStart.duration(to: ContinuousClock.now))
            response = result
            pendingEvaluation = PendingManualEvaluation(testCase: testCase, startedAt: startedAt,
                transcript: transcript, response: result, speechSeconds: pendingSpeechSeconds,
                finalizationSeconds: pendingFinalizationSeconds, llmSeconds: llmSeconds,
                totalSeconds: seconds(totalStart.duration(to: ContinuousClock.now)) + pendingSpeechSeconds + pendingFinalizationSeconds,
                error: nil)
        } catch {
            let llmSeconds = seconds(llmStart.duration(to: ContinuousClock.now))
            errorMessage = error.localizedDescription
            pendingEvaluation = PendingManualEvaluation(testCase: testCase, startedAt: startedAt,
                transcript: transcript, response: nil, speechSeconds: pendingSpeechSeconds,
                finalizationSeconds: pendingFinalizationSeconds, llmSeconds: llmSeconds,
                totalSeconds: seconds(totalStart.duration(to: ContinuousClock.now)) + pendingSpeechSeconds + pendingFinalizationSeconds,
                error: error.localizedDescription)
        }
        isRequesting = false
    }

    private func loadSuite() {
        let names = ["test_cases_v1.0", "test_cases_v2.0_supplement"]
        let allCases = names.flatMap { name -> [AutomatedTestCase] in
            guard let url = Bundle.main.url(forResource: name, withExtension: "json"),
                  let data = try? Data(contentsOf: url),
                  let suite = try? JSONDecoder().decode(AutomatedTestSuite.self, from: data) else { return [] }
            return suite.cases
        }
        guard !allCases.isEmpty else { errorMessage = "无法读取内置人工测试用例。"; return }
        cases = allCases.filter { !$0.canRunAutomatically }
        selectedCaseID = cases.first?.caseId
        if let first = cases.first {
            transcriptDraft = (first.inputMode.contains("系统") || first.inputMode.contains("语音")) ? "" : first.input
        }
    }

    private func loadRecords() {
        guard let data = try? Data(contentsOf: storageURL),
              let decoded = try? decoder.decode([ManualEvaluationRecord].self, from: data) else { return }
        records = decoded
    }

    private func persist() { if let data = try? encoder.encode(records) { try? data.write(to: storageURL, options: .atomic) } }
    private var encoder: JSONEncoder { let value = JSONEncoder(); value.outputFormatting = [.prettyPrinted, .sortedKeys]; value.dateEncodingStrategy = .iso8601; return value }
    private var decoder: JSONDecoder { let value = JSONDecoder(); value.dateDecodingStrategy = .iso8601; return value }
    private func seconds(_ duration: Duration) -> Double { let value = duration.components; return Double(value.seconds) + Double(value.attoseconds) / 1e18 }
    private func optional(_ value: Int?) -> String { value.map(String.init) ?? "" }
    private func format(_ value: Double) -> String { String(format: "%.3f", value) }
    private func csvEscape(_ value: String) -> String { "\"" + value.replacingOccurrences(of: "\"", with: "\"\"") + "\"" }
}
