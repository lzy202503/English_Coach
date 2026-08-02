import SwiftUI

struct AutomatedEvaluationView: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var runner: AutomatedEvaluationRunner
    @State private var exportURL: URL?

    init(configuration: ModelConfiguration) {
        _runner = StateObject(wrappedValue: AutomatedEvaluationRunner(configuration: configuration))
    }

    var body: some View {
        NavigationStack {
            List {
                Section("自动测评") {
                    metric("可自动执行", "\(runner.runnableCases.count)")
                    metric("需真机/人工", "\(runner.manualCases.count)")
                    metric("已完成", "\(runner.results.count)")
                    metric("通过率", runner.passRate.formatted(.percent.precision(.fractionLength(1))))
                    if runner.isRunning {
                        ProgressView(value: Double(runner.results.count), total: Double(max(runner.runnableCases.count, 1)))
                        Text("正在执行 \(runner.currentCaseId ?? "")").font(.caption).foregroundStyle(.secondary)
                        Button("停止", role: .destructive) { runner.cancel() }
                    } else {
                        Button("运行 P0 文本用例") { runner.run(priority: "P0") }
                        Button("运行全部文本用例") { runner.run() }
                    }
                    Text("文本及固定上下文用例会自动调用当前配置的模型。真机语音、权限、噪声和设备体验用例保留为人工测试，不会自动消耗请求。")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                if !runner.results.isEmpty {
                    Section("结果与导出") {
                        Button("准备 CSV") { exportURL = try? runner.exportCSV() }
                        Button("准备 JSON") { exportURL = try? runner.exportJSON() }
                        if let exportURL {
                            // Source: https://developer.apple.com/documentation/swiftui/sharelink
                            ShareLink(item: exportURL) { Label("分享结果文件", systemImage: "square.and.arrow.up") }
                        }
                    }
                    Section("逐项结果") {
                        ForEach(runner.results.reversed()) { result in
                            VStack(alignment: .leading, spacing: 4) {
                                Label("\(result.caseId) · \(result.title)", systemImage: result.passed ? "checkmark.circle.fill" : "xmark.circle.fill")
                                    .foregroundStyle(result.passed ? .green : .red)
                                Text("\(String(format: "%.2fs", result.durationSeconds)) · intent \(result.intentPassed ? "✓" : "×") · clarify \(result.clarificationPassed ? "✓" : "×")")
                                    .font(.caption).foregroundStyle(.secondary)
                                if let error = result.error { Text(error).font(.caption).foregroundStyle(.red) }
                            }
                        }
                    }
                }
                if let error = runner.errorMessage { Section { Text(error).foregroundStyle(.red) } }
            }
            .navigationTitle("自动测评")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } } }
        }
    }

    private func metric(_ title: String, _ value: String) -> some View {
        HStack { Text(title); Spacer(); Text(value).foregroundStyle(.secondary) }
    }
}
