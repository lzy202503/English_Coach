import SwiftUI

struct ManualEvaluationView: View {
    @Environment(\.dismiss) private var dismiss
    @StateObject private var runner: ManualEvaluationRunner
    @State private var exportURL: URL?
    @State private var showingResults = false

    init(configuration: ModelConfiguration) {
        _runner = StateObject(wrappedValue: ManualEvaluationRunner(configuration: configuration))
    }

    var body: some View {
        NavigationStack {
            List {
                Section("进度") {
                    ProgressView(value: runner.progress)
                    metric("已完成用例", "\(runner.completedCaseIDs.count)/\(runner.cases.count)")
                    Button("查看与导出记录") { showingResults = true }
                }
                Section("人工测试用例") {
                    ForEach(runner.cases) { testCase in
                        NavigationLink {
                            ManualCaseExecutionView(runner: runner, testCase: testCase)
                        } label: {
                            HStack {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text("\(testCase.caseId) · \(testCase.title)")
                                    Text("\(testCase.category) · \(testCase.inputMode) · \(testCase.priority)")
                                        .font(.caption).foregroundStyle(.secondary)
                                }
                                Spacer()
                                if runner.completedCaseIDs.contains(testCase.caseId) {
                                    Image(systemName: "checkmark.circle.fill").foregroundStyle(.green)
                                }
                            }
                        }
                    }
                }
            }
            .navigationTitle("人工测试")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } } }
            .sheet(isPresented: $showingResults) {
                ManualResultsView(runner: runner, exportURL: $exportURL)
            }
        }
    }

    private func metric(_ title: String, _ value: String) -> some View {
        HStack { Text(title); Spacer(); Text(value).foregroundStyle(.secondary) }
    }
}

private struct ManualCaseExecutionView: View {
    @ObservedObject var runner: ManualEvaluationRunner
    @ObservedObject private var speechRecognizer: SpeechRecognizer
    let testCase: AutomatedTestCase

    init(runner: ManualEvaluationRunner, testCase: AutomatedTestCase) {
        self.runner = runner
        self.testCase = testCase
        speechRecognizer = runner.speechRecognizer
    }

    var body: some View {
        Form {
            Section("测试要求") {
                detail("输入方式", testCase.inputMode)
                detail("环境", testCase.environment)
                detail("网络", testCase.network)
                Text(testCase.expectedBehavior)
                Text("硬失败：\(testCase.hardFailureIf)").font(.footnote).foregroundStyle(.red)
            }

            if testCase.inputMode.contains("系统") {
                Section("执行") {
                    Text(testCase.input).foregroundStyle(.secondary)
                    Button("已执行，进入评分") { runner.evaluateWithoutModel() }
                }
            } else {
                Section("预期说法") { Text(testCase.input) }
                Section("实际输入") {
                    TextField("录音转写或手动输入", text: $runner.transcriptDraft, axis: .vertical)
                        .lineLimit(2...6)
                    Button {
                        runner.toggleRecording()
                    } label: {
                        Label(speechRecognizer.isRecording ? "停止录音" : "开始录音",
                              systemImage: speechRecognizer.isRecording ? "stop.circle.fill" : "mic.circle.fill")
                            .foregroundStyle(speechRecognizer.isRecording ? .red : .blue)
                    }
                    if speechRecognizer.isRecording { Text("正在实时转写…").font(.caption).foregroundStyle(.secondary) }
                    Button {
                        runner.runModel()
                    } label: {
                        if runner.isRequesting { ProgressView() } else { Text("发送给教练并评分") }
                    }
                    .disabled(runner.isRequesting || speechRecognizer.isRecording || runner.transcriptDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                }
                if let response = runner.response {
                    Section("模型结果") {
                        Text(response.coachReplyChinese)
                        if let english = response.naturalEnglish { Text(english).font(.headline).textSelection(.enabled) }
                    }
                }
            }
            if let error = runner.errorMessage { Section { Text(error).foregroundStyle(.red) } }
        }
        .navigationTitle(testCase.caseId)
        .navigationBarTitleDisplayMode(.inline)
        .onAppear { runner.select(testCase) }
        .onChange(of: speechRecognizer.transcript) { runner.updateLiveTranscript($0) }
        // Source: https://developer.apple.com/documentation/swiftui/view/sheet(item:ondismiss:content:)
        .sheet(item: $runner.pendingEvaluation) { pending in
            ManualScoreSheet(pending: pending,
                onSave: { asr, meaning, naturalness, explanation, interaction, passed, notes in
                    runner.saveEvaluation(pending, asrScore: asr, meaningScore: meaning,
                        naturalnessScore: naturalness, explanationScore: explanation,
                        interactionScore: interaction, passed: passed, notes: notes)
                },
                onCancel: runner.discardPendingEvaluation)
        }
    }

    private func detail(_ title: String, _ value: String) -> some View {
        HStack(alignment: .top) { Text(title); Spacer(); Text(value).foregroundStyle(.secondary).multilineTextAlignment(.trailing) }
    }
}

private struct ManualScoreSheet: View {
    let pending: PendingManualEvaluation
    let onSave: (Int?, Int?, Int?, Int?, Int, Bool, String) -> Void
    let onCancel: () -> Void
    @State private var asr = 0
    @State private var meaning = 0
    @State private var naturalness = 0
    @State private var explanation = 0
    @State private var interaction = 0
    @State private var passed = true
    @State private var notes = ""

    private var isVoice: Bool { pending.testCase.inputMode.contains("语音") }
    private var hasModelResponse: Bool { pending.response != nil }
    private var isComplete: Bool {
        interaction > 0 && (!isVoice || asr > 0) && (!hasModelResponse || (meaning > 0 && naturalness > 0 && explanation > 0))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("用例结果") {
                    Text("\(pending.testCase.caseId) · \(pending.testCase.title)")
                    Picker("结论", selection: $passed) {
                        Text("通过").tag(true)
                        Text("不通过").tag(false)
                    }.pickerStyle(.segmented)
                    if let error = pending.error { Text("错误：\(error)").foregroundStyle(.red) }
                }
                Section("人工评分（1差，5好）") {
                    if isVoice { scorePicker("转写准确度", selection: $asr) }
                    if hasModelResponse {
                        scorePicker("语义保持", selection: $meaning)
                        scorePicker("英文自然度", selection: $naturalness)
                        scorePicker("讲解帮助度", selection: $explanation)
                    }
                    scorePicker("交互流畅度", selection: $interaction)
                }
                Section("备注") {
                    TextField("记录误识别、失败原因或观察", text: $notes, axis: .vertical).lineLimit(3...6)
                }
                Section("自动记录") {
                    Text("转写：\(pending.transcript.isEmpty ? "不适用" : pending.transcript)")
                    Text(String(format: "语音 %.2fs · 最终转写 %.2fs · LLM %.2fs · 总计 %.2fs",
                                pending.speechSeconds, pending.finalizationSeconds, pending.llmSeconds, pending.totalSeconds))
                        .font(.caption).foregroundStyle(.secondary)
                }
            }
            .navigationTitle("人工评分")
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("取消", action: onCancel) }
                ToolbarItem(placement: .confirmationAction) {
                    Button("保存") { onSave(optional(asr), optional(meaning), optional(naturalness), optional(explanation), interaction, passed, notes) }
                        .disabled(!isComplete)
                }
            }
            .interactiveDismissDisabled()
            .onAppear { if pending.error != nil { passed = false } }
        }
    }

    private func scorePicker(_ title: String, selection: Binding<Int>) -> some View {
        Picker(title, selection: selection) {
            Text("请选择").tag(0)
            ForEach(1...5, id: \.self) { Text("\($0)").tag($0) }
        }
    }
    private func optional(_ value: Int) -> Int? { value == 0 ? nil : value }
}

private struct ManualResultsView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var runner: ManualEvaluationRunner
    @Binding var exportURL: URL?

    var body: some View {
        NavigationStack {
            List {
                Section("导出") {
                    Button("准备 CSV") { exportURL = try? runner.exportCSV() }
                    Button("准备 JSON") { exportURL = try? runner.exportJSON() }
                    if let exportURL {
                        // Source: https://developer.apple.com/documentation/swiftui/sharelink
                        ShareLink(item: exportURL) { Label("分享记录", systemImage: "square.and.arrow.up") }
                    }
                }
                Section("已保存记录") {
                    ForEach(runner.records.reversed()) { record in
                        VStack(alignment: .leading, spacing: 4) {
                            Label("\(record.caseId) · \(record.title)", systemImage: record.passed ? "checkmark.circle.fill" : "xmark.circle.fill")
                                .foregroundStyle(record.passed ? .green : .red)
                            Text("交互 \(record.interactionScore)/5 · 总计 \(String(format: "%.2fs", record.totalSeconds))")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
            }
            .navigationTitle("人工测试记录")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } } }
        }
    }
}
