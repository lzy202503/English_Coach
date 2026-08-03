import Combine
import Foundation

struct LearnerProfile: Codable, Equatable {
    var level = "A2-B1"
    var englishVariant = "美式英语"
    var explanationLanguage = "中文为主"
    var dailyGoal = 5
}

struct CapsuleSummary: Codable {
    let id: UUID
    let title: String
    let summary: String
    let expressions: [String]
}

struct CapsuleReviewState: Codable {
    var due = Date()
    var reviewCount = 0
    var lastRating: Int?
    var cardJSON: String?
}

enum CapabilityStage: String, Codable, CaseIterable {
    case captured, recalled, responded, transferred, usedInRealLife

    var label: String {
        switch self { case .captured: return "已捕获"; case .recalled: return "能回忆"; case .responded: return "能应对"; case .transferred: return "能迁移"; case .usedInRealLife: return "已实用" }
    }
    var nextAction: String {
        switch self {
        case .captured: return "主动回忆一句"
        case .recalled: return "三轮变式应答"
        case .responded: return "单变量迁移"
        case .transferred: return "记录真实使用"
        case .usedInRealLife: return "巩固薄弱点"
        }
    }
}

struct LearningEvidence: Codable, Identifiable {
    let id: UUID
    let activity: String
    let passed: Bool
    let summary: String
    let createdAt: Date
    let variation: String?
}

struct DialogueNode: Codable, Identifiable, Equatable {
    let id: UUID
    let parentNodeId: UUID?
    let branchId: String
    let turn: Int
    let userText: String
    let roleReply: String
    let sceneState: SceneStateSnapshot
    let feedback: CoachTurnFeedback?
    let communicationEffect: String
    var isKeyNode: Bool
    var keyReason: String
    let createdAt: Date
}

struct SceneHandbook: Codable, Equatable {
    var storyline: [String]
    var turningPoints: [String]
    var reusableExpressions: [String]
    var languageNotes: [String]
    var responseStrategies: [String]
    var referenceDialogue: [String]
    var sourceNodeIds: [UUID]
    var version: Int

    static let empty = SceneHandbook(storyline: [], turningPoints: [], reusableExpressions: [], languageNotes: [], responseStrategies: [], referenceDialogue: [], sourceNodeIds: [], version: 0)
}

struct ScenarioCapsule: Codable, Identifiable {
    let id: UUID
    var title: String
    var summary: String
    var category: String
    var relationship: String
    var goal: String
    var expressions: [String]
    var learningPoints: [String]
    var strategy: String
    var tags: [String]
    var sourceText: String
    let createdAt: Date
    var updatedAt: Date
    var mastery: Int
    var rehearsalCount: Int
    var review: CapsuleReviewState
    var capabilityStage: CapabilityStage?
    var evidence: [LearningEvidence]?
    var successfulRehearsalTurns: Int?
    var sceneDefinition: SceneDefinition?
    var dialogueNodes: [DialogueNode]?
    var handbook: SceneHandbook?
    var activeNodeId: UUID?

    var summaryForRequest: CapsuleSummary { .init(id: id, title: title, summary: summary, expressions: expressions) }
    var effectiveStage: CapabilityStage { capabilityStage ?? .captured }
    var nextAction: String { effectiveStage.nextAction }
    var effectiveSceneDefinition: SceneDefinition {
        sceneDefinition ?? SceneDefinition(
            background: summary, roleName: ScenarioCapsule.roleName(for: relationship), relationship: relationship,
            userGoal: goal, roleGoal: "维护自己的立场，同时对合理关切作出真实回应",
            initialStance: "暂不接受，但愿意听完", hiddenFacts: [], maxTurns: 8
        )
    }
    var effectiveNodes: [DialogueNode] { dialogueNodes ?? [] }
    var effectiveHandbook: SceneHandbook { handbook ?? .empty }

    private static func roleName(for relationship: String) -> String {
        if relationship.contains("父") { return "爸爸" }
        if relationship.contains("母") { return "妈妈" }
        if relationship.contains("老板") || relationship.contains("上级") { return "上级" }
        if relationship.contains("客户") { return "客户" }
        return "对话对象"
    }
}

@MainActor
final class CapsuleStore: ObservableObject {
    @Published private(set) var capsules: [ScenarioCapsule] = []
    @Published private(set) var profile = LearnerProfile()
    private let fileURL: URL
    private let encoder: JSONEncoder
    private let decoder: JSONDecoder

    private struct Envelope: Codable {
        let schemaVersion: Int
        var profile: LearnerProfile
        var capsules: [ScenarioCapsule]
    }

    init() {
        let support = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask).first!
        let directory = support.appendingPathComponent("AIContextCoach", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        fileURL = directory.appendingPathComponent("scenario-knowledge-v2.json")
        encoder = JSONEncoder(); encoder.outputFormatting = [.prettyPrinted, .sortedKeys]; encoder.dateEncodingStrategy = .iso8601
        decoder = JSONDecoder(); decoder.dateDecodingStrategy = .iso8601
        load()
    }

    @discardableResult
    func save(_ proposal: CapsuleProposal, sourceText: String) -> ScenarioCapsule {
        if let index = capsules.firstIndex(where: { $0.title.caseInsensitiveCompare(proposal.title) == .orderedSame }) {
            capsules[index].summary = proposal.summary.isEmpty ? capsules[index].summary : proposal.summary
            capsules[index].expressions = Array(Set(capsules[index].expressions + proposal.expressions)).sorted()
            capsules[index].learningPoints = Array(Set(capsules[index].learningPoints + proposal.learningPoints)).sorted()
            capsules[index].tags = Array(Set(capsules[index].tags + proposal.tags)).sorted()
            capsules[index].updatedAt = Date()
            persist()
            return capsules[index]
        }
        let value = ScenarioCapsule(
            id: UUID(), title: proposal.title, summary: proposal.summary, category: proposal.category,
            relationship: proposal.relationship, goal: proposal.goal, expressions: proposal.expressions,
            learningPoints: proposal.learningPoints, strategy: proposal.strategy, tags: proposal.tags,
            sourceText: sourceText, createdAt: Date(), updatedAt: Date(), mastery: 0,
            rehearsalCount: 0, review: .init(), capabilityStage: .captured,
            evidence: [], successfulRehearsalTurns: 0,
            sceneDefinition: SceneDefinition(
                background: proposal.summary, roleName: roleName(for: proposal.relationship), relationship: proposal.relationship,
                userGoal: proposal.goal, roleGoal: "维护自己的立场，同时对合理关切作出真实回应",
                initialStance: "暂不接受，但愿意听完", hiddenFacts: [], maxTurns: 8
            ), dialogueNodes: [], handbook: .empty, activeNodeId: nil
        )
        capsules.insert(value, at: 0); persist(); return value
    }

    func delete(_ id: UUID) { capsules.removeAll { $0.id == id }; persist() }
    func updateProfile(_ value: LearnerProfile) { profile = value; persist() }

    func markRehearsed(_ id: UUID) {
        guard let index = capsules.firstIndex(where: { $0.id == id }) else { return }
        capsules[index].rehearsalCount += 1; capsules[index].updatedAt = Date(); persist()
    }

    func updateReview(_ id: UUID, state: CapsuleReviewState) {
        guard let index = capsules.firstIndex(where: { $0.id == id }) else { return }
        capsules[index].review = state
        capsules[index].updatedAt = Date(); persist()
    }

    func updateSceneDefinition(_ id: UUID, definition: SceneDefinition) {
        guard let index = capsules.firstIndex(where: { $0.id == id }) else { return }
        capsules[index].sceneDefinition = definition
        capsules[index].updatedAt = Date()
        persist()
    }

    func recordSceneTurn(_ capsuleID: UUID, node: DialogueNode) {
        guard let index = capsules.firstIndex(where: { $0.id == capsuleID }) else { return }
        guard !(capsules[index].dialogueNodes ?? []).contains(where: { $0.id == node.id }) else { return }
        var nodes = capsules[index].dialogueNodes ?? []
        nodes.append(node)
        var handbook = capsules[index].handbook ?? .empty
        let roleName = capsules[index].effectiveSceneDefinition.roleName
        let storyStep = "第\(node.turn)轮：你说“\(node.userText)”；\(roleName)回应“\(node.roleReply)”；态度变为\(node.sceneState.stance)。"
        handbook.storyline = uniqueTail(handbook.storyline + [storyStep], limit: 24)
        if node.isKeyNode, !node.keyReason.isEmpty { handbook.turningPoints = uniqueTail(handbook.turningPoints + [node.keyReason], limit: 12); handbook.responseStrategies = uniqueTail(handbook.responseStrategies + [node.keyReason], limit: 16) }
        if let feedback = node.feedback {
            if !feedback.improved.isEmpty { handbook.reusableExpressions = uniqueTail(handbook.reusableExpressions + [feedback.improved], limit: 30) }
            if !feedback.explanationChinese.isEmpty { handbook.languageNotes = uniqueTail(handbook.languageNotes + ["\(feedback.category.isEmpty ? "表达" : feedback.category)：\(feedback.explanationChinese)"], limit: 30) }
        }
        let referenceLine = node.feedback.flatMap { $0.improved.isEmpty ? nil : $0.improved } ?? node.userText
        handbook.referenceDialogue = Array((handbook.referenceDialogue + ["You: \(referenceLine)", "\(roleName): \(node.roleReply)"]).suffix(24))
        handbook.sourceNodeIds = Array((handbook.sourceNodeIds + [node.id]).reduce(into: [UUID]()) { if !$0.contains($1) { $0.append($1) } }.suffix(50))
        handbook.version += 1
        capsules[index].dialogueNodes = nodes
        capsules[index].handbook = handbook
        capsules[index].activeNodeId = node.id
        capsules[index].updatedAt = Date()
        persist()
    }

    func markNodeForReplay(_ capsuleID: UUID, nodeID: UUID) {
        guard let index = capsules.firstIndex(where: { $0.id == capsuleID }) else { return }
        capsules[index].dialogueNodes = (capsules[index].dialogueNodes ?? []).map { node in
            guard node.id == nodeID else { return node }
            var changed = node; changed.isKeyNode = true
            if changed.keyReason.isEmpty { changed.keyReason = "用户标记为稍后重练" }
            return changed
        }
        capsules[index].updatedAt = Date(); persist()
    }

    func recordEvidence(_ id: UUID, activity: String, passed: Bool, summary: String, variation: String? = nil) {
        guard let index = capsules.firstIndex(where: { $0.id == id }) else { return }
        let current = capsules[index]
        let turns = (current.successfulRehearsalTurns ?? 0) + (["rehearsalTurn", "rehearsal"].contains(activity) && passed ? 1 : 0)
        var stage = current.effectiveStage
        if passed {
            if activity == "realWorldUse" { stage = .usedInRealLife }
            else if activity == "transfer", stage.rawOrder >= CapabilityStage.responded.rawOrder { stage = .transferred }
            else if activity == "rehearsal", variation != nil { stage = .responded }
            else if activity == "recall" { stage = maxStage(stage, .recalled) }
        }
        var evidence = current.evidence ?? []
        evidence.append(.init(id: UUID(), activity: activity, passed: passed, summary: summary, createdAt: Date(), variation: variation))
        capsules[index].capabilityStage = stage
        capsules[index].evidence = Array(evidence.suffix(50))
        capsules[index].successfulRehearsalTurns = turns
        capsules[index].updatedAt = Date()
        persist()
    }

    func dueCapsules(at date: Date = Date()) -> [ScenarioCapsule] { capsules.filter { $0.review.due <= date } }

    func relevant(to text: String) -> [CapsuleSummary] {
        let terms = text.lowercased().components(separatedBy: CharacterSet.alphanumerics.inverted).filter { $0.count > 1 }
        return capsules.compactMap { capsule -> (ScenarioCapsule, Int)? in
            let haystack = ([capsule.title, capsule.summary, capsule.goal] + capsule.tags + capsule.expressions).joined(separator: " ").lowercased()
            let score = terms.filter(haystack.contains).count
            return score > 0 ? (capsule, score) : nil
        }.sorted { $0.1 > $1.1 }.prefix(5).map { $0.0.summaryForRequest }
    }

    func exportURL() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("scenario-capsules.json")
        try encoder.encode(Envelope(schemaVersion: 4, profile: profile, capsules: capsules)).write(to: url, options: .atomic)
        return url
    }

    private func load() {
        guard let data = try? Data(contentsOf: fileURL), let envelope = try? decoder.decode(Envelope.self, from: data) else { return }
        profile = envelope.profile; capsules = envelope.capsules
    }

    private func persist() {
        guard let data = try? encoder.encode(Envelope(schemaVersion: 4, profile: profile, capsules: capsules)) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }

    private func roleName(for relationship: String) -> String {
        if relationship.contains("父") { return "爸爸" }
        if relationship.contains("母") { return "妈妈" }
        if relationship.contains("老板") || relationship.contains("上级") { return "上级" }
        if relationship.contains("客户") { return "客户" }
        return "对话对象"
    }

    private func uniqueTail(_ values: [String], limit: Int) -> [String] {
        var result: [String] = []
        for value in values where !value.isEmpty && !result.contains(value) { result.append(value) }
        return Array(result.suffix(limit))
    }
}

private extension CapabilityStage {
    var rawOrder: Int { CapabilityStage.allCases.firstIndex(of: self) ?? 0 }
}

private func maxStage(_ lhs: CapabilityStage, _ rhs: CapabilityStage) -> CapabilityStage {
    lhs.rawOrder >= rhs.rawOrder ? lhs : rhs
}
