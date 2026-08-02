import Combine
import Foundation

struct AutomatedTestSuite: Decodable {
    let version: String
    let cases: [AutomatedTestCase]
}

struct AutomatedTestCase: Decodable, Identifiable {
    var id: String { caseId }
    let caseId: String
    let category: String
    let title: String
    let priority: String
    let inputMode: String
    let input: String
    let context: String
    let expectedIntent: String
    let expectedBehavior: String
    let referenceEnglish: String
    let expectedExplanation: String
    let shouldClarify: Bool
    let environment: String
    let network: String
    let hardFailureIf: String
    let tags: String

    var canRunAutomatically: Bool {
        inputMode == "键盘文本" && !input.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty
    }
}

struct AutomatedTestResult: Codable, Identifiable {
    let id: UUID
    let runId: UUID
    let caseId: String
    let category: String
    let title: String
    let startedAt: Date
    let durationSeconds: Double
    let passed: Bool
    let intentPassed: Bool
    let clarificationPassed: Bool
    let referenceOverlap: Double?
    let explanationPassed: Bool
    let actualIntent: String?
    let actualEnglish: String?
    let error: String?
}

@MainActor
final class AutomatedEvaluationRunner: ObservableObject {
    @Published private(set) var suite: AutomatedTestSuite?
    @Published private(set) var results: [AutomatedTestResult] = []
    @Published private(set) var isRunning = false
    @Published private(set) var currentCaseId: String?
    @Published var errorMessage: String?

    private let configuration: ModelConfiguration
    private var runTask: Task<Void, Never>?

    init(configuration: ModelConfiguration) {
        self.configuration = configuration
        loadSuite()
    }

    var runnableCases: [AutomatedTestCase] { suite?.cases.filter(\.canRunAutomatically) ?? [] }
    var manualCases: [AutomatedTestCase] { suite?.cases.filter { !$0.canRunAutomatically } ?? [] }
    var passRate: Double {
        guard !results.isEmpty else { return 0 }
        return Double(results.filter(\.passed).count) / Double(results.count)
    }

    func run(priority: String? = nil) {
        guard !isRunning else { return }
        let selected = runnableCases.filter { priority == nil || $0.priority == priority }
        guard !selected.isEmpty else { errorMessage = "没有符合条件的可自动执行用例。"; return }
        isRunning = true
        results = []
        errorMessage = nil
        let runId = UUID()
        runTask = Task {
            for testCase in selected {
                guard !Task.isCancelled else { break }
                currentCaseId = testCase.caseId
                results.append(await execute(testCase, runId: runId))
            }
            currentCaseId = nil
            isRunning = false
        }
    }

    func cancel() {
        runTask?.cancel()
        currentCaseId = nil
        isRunning = false
    }

    func exportJSON() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-automated-evaluation.json")
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        encoder.dateEncodingStrategy = .iso8601
        try encoder.encode(results).write(to: url, options: .atomic)
        return url
    }

    func exportCSV() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-automated-evaluation.csv")
        let header = "case_id,category,title,passed,intent_passed,clarification_passed,reference_overlap,explanation_passed,duration_seconds,actual_intent,actual_english,error"
        let rows = results.map { result in
            [result.caseId, result.category, result.title, String(result.passed), String(result.intentPassed),
             String(result.clarificationPassed), result.referenceOverlap.map { String(format: "%.3f", $0) } ?? "",
             String(result.explanationPassed), String(format: "%.3f", result.durationSeconds), result.actualIntent ?? "",
             result.actualEnglish ?? "", result.error ?? ""].map(csvEscape).joined(separator: ",")
        }
        try ([header] + rows).joined(separator: "\n").data(using: .utf8)?.write(to: url, options: .atomic)
        return url
    }

    private func loadSuite() {
        // Bundle resources: https://developer.apple.com/documentation/foundation/bundle/url(forresource:withextension:)
        do {
            let names = ["test_cases_v1.0", "test_cases_v2.0_supplement"]
            let cases = try names.flatMap { name -> [AutomatedTestCase] in
                guard let url = Bundle.main.url(forResource: name, withExtension: "json") else {
                    throw CocoaError(.fileNoSuchFile)
                }
                return try JSONDecoder().decode(AutomatedTestSuite.self, from: Data(contentsOf: url)).cases
            }
            suite = AutomatedTestSuite(cases: cases)
        } catch { errorMessage = "测试集读取失败：\(error.localizedDescription)" }
    }

    private func execute(_ testCase: AutomatedTestCase, runId: UUID) async -> AutomatedTestResult {
        let start = ContinuousClock.now
        do {
            let service = try RewriteServiceFactory.make(configuration)
            let history = testCase.context == "无" ? [] : [ChatTurn(role: "user", content: "前置上下文：\(testCase.context)")]
            let response = try await service.rewrite(.init(transcript: testCase.input, tone: .conversational, history: history))
            let expectedIntent = CoachIntent(rawValue: testCase.expectedIntent)
            let intentPassed = expectedIntent == nil || response.intent == expectedIntent
            let clarificationPassed = response.needsClarification == testCase.shouldClarify
            let explanationPassed = !response.coachReplyChinese.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty &&
                (response.naturalEnglish == nil || !response.naturalnessPoints.isEmpty)
            let overlap = referenceOverlap(reference: testCase.referenceEnglish, actual: response.naturalEnglish)
            let referencePassed = overlap.map { $0 >= 0.45 } ?? true
            let passed = intentPassed && clarificationPassed && explanationPassed && referencePassed
            return makeResult(testCase, runId, start, passed, intentPassed, clarificationPassed, overlap,
                              explanationPassed, response.intent.rawValue, response.naturalEnglish, nil)
        } catch {
            return makeResult(testCase, runId, start, false, false, false, nil, false, nil, nil, error.localizedDescription)
        }
    }

    private func makeResult(_ testCase: AutomatedTestCase, _ runId: UUID, _ start: ContinuousClock.Instant,
                            _ passed: Bool, _ intentPassed: Bool, _ clarificationPassed: Bool,
                            _ overlap: Double?, _ explanationPassed: Bool, _ actualIntent: String?,
                            _ actualEnglish: String?, _ error: String?) -> AutomatedTestResult {
        let components = start.duration(to: ContinuousClock.now).components
        let seconds = Double(components.seconds) + Double(components.attoseconds) / 1e18
        return AutomatedTestResult(id: UUID(), runId: runId, caseId: testCase.caseId, category: testCase.category,
            title: testCase.title, startedAt: Date(), durationSeconds: seconds, passed: passed,
            intentPassed: intentPassed, clarificationPassed: clarificationPassed, referenceOverlap: overlap,
            explanationPassed: explanationPassed, actualIntent: actualIntent, actualEnglish: actualEnglish, error: error)
    }

    private func referenceOverlap(reference: String, actual: String?) -> Double? {
        guard !reference.hasPrefix("不要求固定英文") else { return nil }
        guard let actual, !actual.isEmpty else { return 0 }
        let referenceTokens = Set(tokens(reference))
        let actualTokens = Set(tokens(actual))
        guard !referenceTokens.isEmpty else { return nil }
        return Double(referenceTokens.intersection(actualTokens).count) / Double(referenceTokens.count)
    }

    private func tokens(_ text: String) -> [String] {
        text.lowercased().components(separatedBy: CharacterSet.alphanumerics.inverted).filter { !$0.isEmpty }
    }

    private func csvEscape(_ value: String) -> String { "\"" + value.replacingOccurrences(of: "\"", with: "\"\"") + "\"" }
}
