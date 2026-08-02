import Combine
import Foundation

@MainActor
final class EvaluationStore: ObservableObject {
    @Published private(set) var records: [EvaluationRecord] = []
    private let storageURL: URL

    init() {
        let directory = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("NativeEnglishDemo", isDirectory: true)
        try? FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        storageURL = directory.appendingPathComponent("evaluation-records.json")
        if let data = try? Data(contentsOf: storageURL),
           let decoded = try? JSONDecoder.demo.decode([EvaluationRecord].self, from: data) {
            records = decoded
        }
    }

    func append(_ record: EvaluationRecord) {
        records.append(record)
        persist()
    }

    func setRating(recordID: UUID, rating: Int) {
        guard let index = records.firstIndex(where: { $0.id == recordID }) else { return }
        records[index].userRating = rating
        persist()
    }

    func clear() {
        records = []
        persist()
    }

    var successRate: Double {
        guard !records.isEmpty else { return 0 }
        return Double(records.filter(\.success).count) / Double(records.count)
    }

    var averageTotalSeconds: Double { average(records.map(\.totalSeconds)) }
    var p50TotalSeconds: Double { percentile(records.map(\.totalSeconds), 0.50) }
    var p95TotalSeconds: Double { percentile(records.map(\.totalSeconds), 0.95) }

    func exportJSON() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-evaluation.json")
        try JSONEncoder.demo.encode(records).write(to: url, options: .atomic)
        return url
    }

    func exportCSV() throws -> URL {
        let url = FileManager.default.temporaryDirectory.appendingPathComponent("NaturalEnglish-evaluation.csv")
        let header = "id,created_at,success,intent,speech_seconds,finalization_seconds,llm_seconds,total_seconds,model_mode,user_rating,error_type,transcript"
        let rows = records.map { record in
            [
                record.id.uuidString,
                ISO8601DateFormatter().string(from: record.createdAt),
                String(record.success),
                record.intent?.rawValue ?? "",
                format(record.speechSeconds),
                format(record.finalizationSeconds),
                format(record.llmSeconds),
                format(record.totalSeconds),
                record.modelMode,
                record.userRating.map(String.init) ?? "",
                record.errorType ?? "",
                record.transcript
            ].map(csvEscape).joined(separator: ",")
        }
        try ([header] + rows).joined(separator: "\n").data(using: .utf8)?.write(to: url, options: .atomic)
        return url
    }

    private func persist() {
        if let data = try? JSONEncoder.demo.encode(records) { try? data.write(to: storageURL, options: .atomic) }
    }

    private func average(_ values: [Double]) -> Double {
        values.isEmpty ? 0 : values.reduce(0, +) / Double(values.count)
    }

    private func percentile(_ values: [Double], _ fraction: Double) -> Double {
        let sorted = values.sorted()
        guard !sorted.isEmpty else { return 0 }
        let index = min(sorted.count - 1, Int((Double(sorted.count - 1) * fraction).rounded()))
        return sorted[index]
    }

    private func format(_ value: Double) -> String { String(format: "%.3f", value) }

    private func csvEscape(_ value: String) -> String {
        "\"" + value.replacingOccurrences(of: "\"", with: "\"\"") + "\""
    }
}

private extension JSONEncoder {
    static var demo: JSONEncoder {
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        encoder.dateEncodingStrategy = .iso8601
        return encoder
    }
}

private extension JSONDecoder {
    static var demo: JSONDecoder {
        let decoder = JSONDecoder()
        decoder.dateDecodingStrategy = .iso8601
        return decoder
    }
}
