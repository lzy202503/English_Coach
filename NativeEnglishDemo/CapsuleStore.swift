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

    var summaryForRequest: CapsuleSummary { .init(id: id, title: title, summary: summary, expressions: expressions) }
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
            rehearsalCount: 0, review: .init()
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
        let delta = state.lastRating.map { [ -10, 4, 10, 15 ][$0 - 1] } ?? 0
        capsules[index].mastery = min(100, max(0, capsules[index].mastery + delta))
        capsules[index].updatedAt = Date(); persist()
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
        try encoder.encode(Envelope(schemaVersion: 2, profile: profile, capsules: capsules)).write(to: url, options: .atomic)
        return url
    }

    private func load() {
        guard let data = try? Data(contentsOf: fileURL), let envelope = try? decoder.decode(Envelope.self, from: data) else { return }
        profile = envelope.profile; capsules = envelope.capsules
    }

    private func persist() {
        guard let data = try? encoder.encode(Envelope(schemaVersion: 2, profile: profile, capsules: capsules)) else { return }
        try? data.write(to: fileURL, options: .atomic)
    }
}
