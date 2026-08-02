import SwiftUI

struct EvaluationView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var store: EvaluationStore
    @State private var exportURL: URL?
    @State private var exportError: String?
    @State private var confirmingClear = false

    var body: some View {
        NavigationStack {
            List {
                Section("性能摘要") {
                    metric("测试轮次", "\(store.records.count)")
                    metric("成功率", store.successRate.formatted(.percent.precision(.fractionLength(1))))
                    metric("平均总耗时", seconds(store.averageTotalSeconds))
                    metric("P50 总耗时", seconds(store.p50TotalSeconds))
                    metric("P95 总耗时", seconds(store.p95TotalSeconds))
                }
                Section("导出") {
                    Text("CSV适合用 Excel 分析；JSON保留完整结构，适合脚本或 Codex 复盘。导出内容包含转写文本，请仅分享给可信人员。")
                        .font(.footnote).foregroundStyle(.secondary)
                    Button("准备 CSV") { prepareExport(csv: true) }
                    Button("准备 JSON") { prepareExport(csv: false) }
                    if let exportURL {
                        // Source: https://developer.apple.com/documentation/swiftui/sharelink
                        ShareLink(item: exportURL) { Label("分享导出文件", systemImage: "square.and.arrow.up") }
                    }
                    if let exportError { Text(exportError).foregroundStyle(.red) }
                }
                Section("最近记录") {
                    ForEach(store.records.suffix(20).reversed()) { record in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(record.transcript).lineLimit(2)
                            Text("\(record.intent?.rawValue ?? "失败") · LLM \(seconds(record.llmSeconds)) · 总计 \(seconds(record.totalSeconds))")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
                Section {
                    Button("清除本地评测数据", role: .destructive) { confirmingClear = true }
                }
            }
            .navigationTitle("评测与导出")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } } }
            .confirmationDialog("确定清除全部本地评测数据？", isPresented: $confirmingClear) {
                Button("清除", role: .destructive) { store.clear(); exportURL = nil }
            }
        }
    }

    private func metric(_ title: String, _ value: String) -> some View {
        HStack { Text(title); Spacer(); Text(value).foregroundStyle(.secondary) }
    }
    private func seconds(_ value: Double) -> String { String(format: "%.2fs", value) }
    private func prepareExport(csv: Bool) {
        do { exportURL = try csv ? store.exportCSV() : store.exportJSON(); exportError = nil }
        catch { exportError = error.localizedDescription }
    }
}
