import Foundation

enum RewriteTone: String, CaseIterable, Identifiable, Codable {
    case conversational = "日常口语"
    case business = "商务"
    case concise = "简洁"
    case polite = "礼貌"
    var id: String { rawValue }
}

enum CoachIntent: String, Codable {
    case express, polish, teach, clarify, scenario, practice, review
}

struct ChatTurn: Codable {
    let role: String
    let content: String
}

struct RewriteRequest: Codable {
    let transcript: String
    let tone: RewriteTone
    let history: [ChatTurn]
    var learnerProfile: LearnerProfile? = nil
    var relevantCapsules: [CapsuleSummary] = []
    var rehearsalState: RehearsalUpdate? = nil
}

struct NaturalnessPoint: Codable, Identifiable {
    var id: String { part + explanationChinese }
    let part: String
    let explanationChinese: String
}

struct SpokenSegment: Codable, Identifiable {
    var id: String { language + text }
    let language: String
    let text: String
}

struct RecommendedExpression: Codable, Identifiable {
    var id: String { english + register }
    let english: String
    let chinese: String
    let register: String
    let rationaleChinese: String
}

struct LearningPoint: Codable, Identifiable {
    var id: String { title + example }
    let title: String
    let explanationChinese: String
    let example: String
}

struct ScenarioFrame: Codable {
    let goal: String
    let relationship: String
    let channel: String
    let tone: String
    let risk: String
}

enum RehearsalMode: String, Codable, CaseIterable, Identifiable {
    case immersion, coached
    var id: String { rawValue }
    var label: String { self == .immersion ? "沉浸演练" : "教练陪练" }
    var subtitle: String { self == .immersion ? "不中断剧情，结束后集中复盘" : "角色回应后给一条关键纠正" }
}

struct SceneDefinition: Codable, Equatable {
    var background: String
    var roleName: String
    var relationship: String
    var userGoal: String
    var roleGoal: String
    var initialStance: String
    var hiddenFacts: [String]
    var maxTurns: Int
}

struct SceneStateSnapshot: Codable, Equatable {
    var emotion: String
    var stance: String
    var goalProgress: Int
    var unresolvedConflict: String
    var turn: Int
    var status: String
}

struct CoachTurnFeedback: Codable, Equatable {
    var original: String
    var improved: String
    var category: String
    var explanationChinese: String
    var priority: String
}

struct BranchSignal: Codable, Equatable {
    var isKey: Bool
    var reason: String
    var suggestedAlternatives: [String]
}

struct EndingDecision: Codable, Equatable {
    var status: String
    var reason: String
    var canRecover: Bool
}

struct PathContext: Codable, Equatable {
    var summary: String
    var establishedFacts: [String]
    var revealedFacts: [String]
    var userCommitments: [String]
    var roleCommitments: [String]
    var unresolvedIssues: [String]
    var recentTurns: [String]
    var immutableConstraints: [String]
}

struct NextLearningTask: Codable, Equatable {
    var type: String
    var prompt: String
    var reason: String
    var sourceNodeId: String?
}

struct DebriefReport: Codable, Equatable {
    var outcome: String
    var outcomeReason: String
    var whatWorked: [String]
    var bestLine: String
    var bestLineNodeId: String?
    var priorityCorrection: String
    var improvedLine: String
    var explanationChinese: String
    var recommendedNodeId: String?
    var nextTask: NextLearningTask?
    var referenceDialogue: [String]
}

struct BranchComparison: Codable, Equatable {
    var parentNodeId: String
    var branchAId: String
    var branchBId: String
    var meaningAccuracy: String
    var languageNaturalness: String
    var relationshipEffect: String
    var goalEffect: String
    var keyDifference: String
    var recommendedUse: String
    var betterForCurrentGoal: String
    var reason: String
    var sourceNodeIds: [String]
}

struct RehearsalUpdate: Codable {
    let active: Bool
    let stage: String
    let role: String
    let goal: String
    let aiTurn: String?
    let debrief: String?
    var turn: Int? = nil
    var passed: Bool? = nil
    var completed: Bool? = nil
    var variation: String? = nil
    var referenceExpression: String? = nil
    var mode: RehearsalMode? = nil
    var sceneDefinition: SceneDefinition? = nil
    var sceneState: SceneStateSnapshot? = nil
    var coachFeedback: CoachTurnFeedback? = nil
    var branchSignal: BranchSignal? = nil
    var endingDecision: EndingDecision? = nil
    var parentNodeId: UUID? = nil
    var branchId: String? = nil
    var pathContext: PathContext? = nil
    var debriefReport: DebriefReport? = nil
    var branchComparison: BranchComparison? = nil
    var nextTask: NextLearningTask? = nil
}

struct CapsuleProposal: Codable {
    let title: String
    let summary: String
    let category: String
    let relationship: String
    let goal: String
    let expressions: [String]
    let learningPoints: [String]
    let strategy: String
    let tags: [String]
    let requiresConfirmation: Bool
}

struct SkillTrace: Codable, Identifiable {
    var id: String { name + version }
    let name: String
    let version: String
    let status: String
}

struct ResponseMetrics: Codable {
    let providerMs: Int?
    let totalMs: Int?
    let model: String?
    let inputTokens: Int?
    let outputTokens: Int?
}

struct RequestExpression: Codable { let english: String; let chinese: String; let explanationChinese: String }
struct KeyPhrase: Codable, Identifiable { var id: String { text + chinese }; let text: String; let chinese: String; let noteChinese: String; let language: String }
struct ExampleSentence: Codable, Identifiable { var id: String { english + chinese }; let english: String; let chinese: String; let relatedPhrase: String? }
struct SceneContinuity: Codable { let relation: String; let reasonChinese: String; let parentNodeHint: String? }

struct RewriteResponse: Codable {
    let intent: CoachIntent
    let coachReplyChinese: String
    let originalText: String
    let naturalEnglish: String?
    let alternative: String?
    let naturalnessPoints: [NaturalnessPoint]
    let examples: [String]
    let spokenSegments: [SpokenSegment]
    let needsClarification: Bool
    let suggestedActions: [String]
    var contractVersion: Int? = nil
    var routeConfidence: Double? = nil
    var scenarioFrame: ScenarioFrame? = nil
    var recommendedExpressions: [RecommendedExpression]? = nil
    var learningPoints: [LearningPoint]? = nil
    var rehearsalUpdate: RehearsalUpdate? = nil
    var capsuleProposal: CapsuleProposal? = nil
    var skillTrace: [SkillTrace]? = nil
    var metrics: ResponseMetrics? = nil
    var warnings: [String]? = nil
    var requestExpression: RequestExpression? = nil
    var keyPhrases: [KeyPhrase]? = nil
    var exampleSentences: [ExampleSentence]? = nil
    var sceneContinuity: SceneContinuity? = nil
}

enum MessageRole: String, Codable { case user, assistant }
enum MessageStatus: String, Codable { case sending, completed, failed }

struct ConversationMessage: Identifiable, Codable {
    let id: UUID
    let role: MessageRole
    var text: String
    var response: RewriteResponse?
    var status: MessageStatus
    let createdAt: Date

    init(
        id: UUID = UUID(),
        role: MessageRole,
        text: String,
        response: RewriteResponse? = nil,
        status: MessageStatus = .completed,
        createdAt: Date = Date()
    ) {
        self.id = id
        self.role = role
        self.text = text
        self.response = response
        self.status = status
        self.createdAt = createdAt
    }
}

struct EvaluationRecord: Identifiable, Codable {
    let id: UUID
    let createdAt: Date
    let transcript: String
    let intent: CoachIntent?
    let speechSeconds: Double
    let finalizationSeconds: Double
    let llmSeconds: Double
    let totalSeconds: Double
    let success: Bool
    let errorType: String?
    let modelMode: String
    var userRating: Int?
}
