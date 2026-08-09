import SwiftUI
import UIKit

struct ContentView: View {
    @StateObject private var configuration: ModelConfiguration
    @StateObject private var evaluation: EvaluationStore
    @StateObject private var capsuleStore: CapsuleStore
    @StateObject private var viewModel: ConversationViewModel
    @State private var selectedTab = 0
    @State private var showingSettings = false
    @State private var showingEvaluation = false
    @State private var showingAutomatedEvaluation = false
    @State private var showingManualEvaluation = false

    init() {
        let configuration = ModelConfiguration()
        let evaluation = EvaluationStore()
        let capsuleStore = CapsuleStore()
        _configuration = StateObject(wrappedValue: configuration)
        _evaluation = StateObject(wrappedValue: evaluation)
        _capsuleStore = StateObject(wrappedValue: capsuleStore)
        _viewModel = StateObject(wrappedValue: ConversationViewModel(configuration: configuration, evaluation: evaluation, capsuleStore: capsuleStore))
    }

    var body: some View {
        TabView(selection: $selectedTab) {
            NavigationStack {
                Group {
                    if viewModel.theaterSurface == .setup {
                        SceneSetupView(viewModel: viewModel, cancel: { viewModel.closeTheater() })
                    } else if viewModel.theaterSurface == .theater {
                        SceneTheaterView(viewModel: viewModel, close: {
                            viewModel.closeTheater()
                            selectedTab = 1
                        })
                    } else if viewModel.messages.isEmpty {
                        SceneLauncherHome(
                            viewModel: viewModel,
                            capsuleStore: capsuleStore,
                            openProfile: { selectedTab = 3 }
                        )
                    } else {
                        VStack(spacing: 0) {
                            ConversationHeader { viewModel.clearConversation() }
                            ConversationList(viewModel: viewModel)
                        }
                        .safeAreaInset(edge: .bottom) { VoiceComposerView(viewModel: viewModel, speechRecognizer: viewModel.speechRecognizer) }
                    }
                }
                .toolbar(.hidden, for: .navigationBar)
                .toolbar(viewModel.theaterSurface == nil ? .visible : .hidden, for: .tabBar)
            }.tabItem { Label("场景", systemImage: "record.circle") }.tag(0)
            CapsuleListView(store: capsuleStore,
                practice: { capsule in selectedTab = 0; viewModel.startPractice(capsule) },
                practiceFromNode: { capsule, node in selectedTab = 0; viewModel.startPractice(capsule, from: node) },
                transfer: { capsule in selectedTab = 0; viewModel.startTransfer(capsule) },
                recall: { capsule in selectedTab = 0; viewModel.prepareRecall(capsule) },
                speak: { text in viewModel.player.speak([.init(language: "en-US", text: text)]) })
                .tabItem { Label("胶囊", systemImage: "books.vertical.fill") }.tag(1)
            ReviewCenterView(store: capsuleStore, configuration: configuration,
                practice: { capsule in selectedTab = 0; viewModel.startPractice(capsule) },
                recall: { capsule, _ in selectedTab = 0; viewModel.prepareRecall(capsule) })
                .tabItem { Label("复习", systemImage: "arrow.clockwise.circle.fill") }.tag(2)
            ProfileHubView(store: capsuleStore, openSettings: { showingSettings = true }, openMetrics: { showingEvaluation = true }, openAutomatic: { showingAutomatedEvaluation = true }, openManual: { showingManualEvaluation = true })
                .tabItem { Label("我的", systemImage: "person.fill") }.tag(3)
        }
        .sheet(isPresented: $showingSettings) { ModelSettingsView(configuration: configuration, automaticPlayback: $viewModel.automaticPlayback, automaticVoiceSend: $viewModel.automaticVoiceSend) }
        .sheet(isPresented: $showingEvaluation) { EvaluationView(store: evaluation) }
        .sheet(isPresented: $showingAutomatedEvaluation) { AutomatedEvaluationView(configuration: configuration) }
        .sheet(isPresented: $showingManualEvaluation) { ManualEvaluationView(configuration: configuration) }
        .alert("提示", isPresented: Binding(get: { viewModel.errorMessage != nil }, set: { if !$0 { viewModel.errorMessage = nil } })) { Button("好", role: .cancel) {} } message: { Text(viewModel.errorMessage ?? "") }
    }
}

private enum ScenePalette {
    static let paper = Color(red: 1.0, green: 0.988, blue: 0.973)
    static let ink = Color(red: 0.09, green: 0.09, blue: 0.09)
    static let muted = Color(red: 0.42, green: 0.45, blue: 0.50)
    static let blue = Color(red: 0.145, green: 0.388, blue: 0.922)
    static let coral = Color(red: 1.0, green: 0.357, blue: 0.271)
}

private struct SceneLauncherHome: View {
    @ObservedObject var viewModel: ConversationViewModel
    @ObservedObject var capsuleStore: CapsuleStore
    let openProfile: () -> Void
    @State private var text = ""
    @State private var editing = false
    @FocusState private var editorFocused: Bool

    private var recent: ScenarioCapsule? { capsuleStore.capsules.first }

    var body: some View {
        ScrollView {
            VStack(spacing: 0) {
                HStack(alignment: .center) {
                    HStack(spacing: 5) {
                        Text("开口之前").font(.system(size: 24, weight: .bold))
                        Text("···").font(.system(size: 14, weight: .bold)).foregroundStyle(ScenePalette.blue)
                    }
                    Spacer()
                    Button(action: openProfile) {
                        Image(systemName: "person.crop.circle").font(.system(size: 30)).foregroundStyle(ScenePalette.ink)
                    }
                    .accessibilityLabel("我的")
                }
                .padding(.top, 18)

                VStack(alignment: .leading, spacing: 12) {
                    Text("想对谁，说什么？")
                        .font(.system(size: 36, weight: .bold))
                        .foregroundStyle(ScenePalette.ink)
                    Text(viewModel.learningPrompt ?? "说出情境，我会把关系、目的和语气一起考虑")
                        .font(.system(size: 16))
                        .foregroundStyle(viewModel.learningPrompt == nil ? ScenePalette.muted : ScenePalette.blue)
                    HStack {
                        Text("对谁说"); Spacer(); Text("·").foregroundStyle(ScenePalette.blue); Spacer()
                        Text("想达到什么"); Spacer(); Text("·").foregroundStyle(ScenePalette.blue); Spacer()
                        Text("希望什么语气")
                    }
                    .font(.system(size: 14))
                    .foregroundStyle(ScenePalette.muted)
                    .padding(.top, 8)
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, 46)

                ZStack {
                    Circle().stroke(ScenePalette.blue.opacity(0.10), lineWidth: 1).frame(width: 196, height: 196)
                    Circle().stroke(ScenePalette.blue.opacity(0.18), lineWidth: 1).frame(width: 154, height: 154)
                    Button {
                        viewModel.toggleRecording { transcript in
                            text = transcript
                            editing = !transcript.isEmpty
                            editorFocused = !transcript.isEmpty
                        }
                    } label: {
                        Circle()
                            .fill(viewModel.speechRecognizer.isRecording ? ScenePalette.coral : ScenePalette.blue)
                            .frame(width: 112, height: 112)
                            .overlay {
                                Image(systemName: viewModel.speechRecognizer.isRecording ? "stop.fill" : "mic.fill")
                                    .font(.system(size: 43, weight: .medium)).foregroundStyle(.white)
                            }
                    }
                    .accessibilityLabel(viewModel.speechRecognizer.isRecording ? "停止录音" : "开始录音")
                }
                .frame(height: 206)
                .padding(.top, 30)

                Text(viewModel.speechRecognizer.isRecording ? "正在聆听，点击停止" : viewModel.learningPrompt == nil ? "点击，说说发生了什么" : "点击，说出你的回忆答案")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(ScenePalette.ink)
                Button(editing || !text.isEmpty ? "编辑文字草稿" : "键盘输入") {
                    editing = true; editorFocused = true
                }
                .font(.system(size: 15))
                .padding(.top, 5)

                if editing || !text.isEmpty {
                    VStack(spacing: 10) {
                        TextField("输入中文、英文或中英混合…", text: $text, axis: .vertical)
                            .lineLimit(2...4)
                            .padding(12)
                            .background(Color.white, in: RoundedRectangle(cornerRadius: 16))
                            .overlay { RoundedRectangle(cornerRadius: 16).stroke(Color.black.opacity(0.12)) }
                            .focused($editorFocused)
                            .disabled(viewModel.speechRecognizer.isRecording)
                        Button {
                            viewModel.sendText(text); text = ""; editing = false
                        } label: {
                            Text("发送给教练").fontWeight(.semibold).frame(maxWidth: .infinity).padding(.vertical, 12)
                                .foregroundStyle(.white)
                                .background(ScenePalette.blue, in: RoundedRectangle(cornerRadius: 14))
                        }
                        .buttonStyle(.plain)
                        .disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || viewModel.isThinking || viewModel.speechRecognizer.isRecording)
                    }
                    .padding(.top, 8)
                } else {
                    Button {
                        text = "我想委婉地劝爸爸少抽烟"; editing = true; editorFocused = true
                    } label: {
                        HStack(spacing: 12) {
                            Image(systemName: "lightbulb")
                            Text("比如：我想委婉地劝爸爸少抽烟")
                            Spacer()
                        }
                        .font(.system(size: 14)).foregroundStyle(ScenePalette.muted).padding(.vertical, 16)
                    }
                    .buttonStyle(.plain)
                }

                Divider().padding(.top, 20)
                Button {
                    if let recent { viewModel.startPractice(recent) }
                    else { text = "我想委婉地劝爸爸少抽烟"; editing = true; editorFocused = true }
                } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 5) {
                            Text(recent?.title ?? "和爸爸谈戒烟").font(.system(size: 18, weight: .bold)).foregroundStyle(ScenePalette.ink)
                            Text(recent.map { "\($0.effectiveStage.label) · 下一步：\($0.nextAction)" } ?? "示例场景 · 点击试试")
                                .font(.system(size: 13)).foregroundStyle(ScenePalette.muted)
                        }
                        Spacer()
                        Image(systemName: "chevron.right").foregroundStyle(ScenePalette.muted)
                    }
                    .padding(.vertical, 18)
                }
                .buttonStyle(.plain)
            }
            .padding(.horizontal, 28)
        }
        .background(ScenePalette.paper.ignoresSafeArea())
        .onChange(of: viewModel.speechRecognizer.transcript) { latest in
            if viewModel.speechRecognizer.isRecording { text = latest }
        }
    }
}

private struct ConversationHeader: View {
    let close: () -> Void
    var body: some View {
        HStack(spacing: 10) {
            Button(action: close) { Image(systemName: "chevron.left").font(.title3) }
            VStack(alignment: .leading, spacing: 1) {
                Text("场景对话").font(.headline)
                Text("表达 · 讲解 · 排练").font(.caption).foregroundStyle(.secondary)
            }
            Spacer()
            Button(action: close) { Image(systemName: "plus.circle") }
                .accessibilityLabel("新场景")
        }
        .padding(.horizontal, 12).padding(.vertical, 9)
        .background(ScenePalette.paper)
    }
}

private struct ConversationList: View {
    @ObservedObject var viewModel: ConversationViewModel

    var body: some View {
        ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(spacing: 16) {
                    if viewModel.messages.isEmpty { EmptyCoachView() }
                    if let title = viewModel.autoSavedCapsuleTitle { Text("已自动保存到：\(title)").font(.caption).foregroundStyle(.blue) }
                    ForEach(viewModel.messages) { message in
                        MessageBubble(message: message, viewModel: viewModel).id(message.id)
                    }
                }
                .padding()
            }
            .background(Color(.systemGroupedBackground))
            .onChange(of: viewModel.messages.count) { _ in
                guard let id = viewModel.messages.last?.id else { return }
                withAnimation { proxy.scrollTo(id, anchor: .bottom) }
            }
        }
    }
}

private struct EmptyCoachView: View {
    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: "quote.bubble.fill").font(.system(size: 44)).foregroundStyle(.blue)
            Text("直接说出你想表达的内容").font(.title3.bold())
            Text("中文、英文或中英混合都可以。教练会自动判断是帮你表达、润色、讲解还是需要追问。")
                .multilineTextAlignment(.center).foregroundStyle(.secondary)
        }
        .padding(.vertical, 56)
    }
}

private struct MessageBubble: View {
    let message: ConversationMessage
    @ObservedObject var viewModel: ConversationViewModel

    var body: some View {
        HStack(alignment: .top) {
            if message.role == .user { Spacer(minLength: 54) }
            if message.role == .assistant {
                Image(systemName: "graduationcap.fill")
                    .frame(width: 30, height: 30).background(.blue.opacity(0.12), in: Circle()).foregroundStyle(.blue)
            }
            Group {
                if message.status == .sending {
                    ThinkingBubble(startedAt: viewModel.thinkingStartedAt)
                } else if let response = message.response {
                    CoachResponseBubble(
                        response: response,
                        replay: { viewModel.replay(response) },
                        speak: { viewModel.player.speakEnglish($0) },
                        action: viewModel.handleSuggestedAction,
                        rate: { viewModel.rate(messageID: message.id, rating: $0) }
                    )
                } else {
                    Text(message.text).foregroundStyle(message.status == .failed ? .red : .primary)
                }
            }
            .padding(14)
            .background(message.role == .user ? Color.blue : Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18))
            .foregroundStyle(message.role == .user ? Color.white : Color.primary)
            if message.role == .assistant { Spacer(minLength: 24) }
        }
    }
}

private struct ThinkingBubble: View {
    let startedAt: Date?
    var body: some View {
        TimelineView(.periodic(from: .now, by: 0.1)) { context in
            HStack(spacing: 8) {
                ProgressView()
                Text("正在思考… \(elapsed(context.date), specifier: "%.1f")s")
            }.foregroundStyle(.secondary)
        }
    }
    private func elapsed(_ now: Date) -> Double { max(0, now.timeIntervalSince(startedAt ?? now)) }
}

private struct CoachResponseBubble: View {
    let response: RewriteResponse
    let replay: () -> Void
    let speak: (String) -> Void
    let action: (String) -> Void
    let rate: (Int) -> Void
    @State private var showingDetails = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(response.coachReplyChinese)
            if let request = response.requestExpression {
                Text("你的问题可以这样说").font(.subheadline.bold())
                HStack(alignment: .top) { VStack(alignment: .leading) { Text(request.english).fontWeight(.semibold); Text(request.chinese).font(.caption).foregroundStyle(.secondary); Text(request.explanationChinese).font(.caption2).foregroundStyle(.secondary) }; Spacer(); Button { speak(request.english) } label: { Image(systemName: "speaker.wave.2.fill") } }
            }
            if let english = response.naturalEnglish, response.requestExpression == nil, (response.recommendedExpressions ?? []).isEmpty {
                Divider()
                HStack(alignment: .top) {
                    Text(english).font(.title3.weight(.semibold)).textSelection(.enabled)
                    Spacer()
                    Button(action: replay) { Image(systemName: "speaker.wave.2.fill") }
                    Button { UIPasteboard.general.string = english } label: { Image(systemName: "doc.on.doc") }
                }
            }
            if let expressions = response.recommendedExpressions, !expressions.isEmpty {
                Text("你要的表达方案").font(.subheadline.bold())
                ForEach(expressions) { item in
                    HStack(alignment: .top) { VStack(alignment: .leading, spacing: 2) { Text(item.english).fontWeight(.semibold); Text(item.chinese).font(.caption).foregroundStyle(.secondary); Text("\(item.register) · \(item.rationaleChinese)").font(.caption2).foregroundStyle(.secondary) }; Spacer(); Button { speak(item.english) } label: { Image(systemName: "speaker.wave.2.fill") } }.padding(8).background(.blue.opacity(0.05), in: RoundedRectangle(cornerRadius: 9))
                }
            }
            if let phrases = response.keyPhrases, !phrases.isEmpty {
                Text("重点词语").font(.subheadline.bold())
                ForEach(phrases) { item in HStack { VStack(alignment: .leading) { Text(item.text).foregroundStyle(.blue).fontWeight(.semibold); Text("\(item.chinese) · \(item.noteChinese)").font(.caption).foregroundStyle(.secondary) }; Spacer(); Button { speak(item.text) } label: { Image(systemName: "speaker.wave.2.fill") } } }
            }
            if let examples = response.exampleSentences, !examples.isEmpty {
                Text("例句").font(.subheadline.bold())
                ForEach(examples) { item in HStack { VStack(alignment: .leading) { Text(item.english); Text(item.chinese).font(.caption).foregroundStyle(.secondary) }; Spacer(); Button { speak(item.english) } label: { Image(systemName: "speaker.wave.2.fill") } } }
            }
            if let frame = response.scenarioFrame, !frame.goal.isEmpty {
                VStack(alignment: .leading, spacing: 3) {
                    Text("场景目标 · \(frame.goal)").font(.caption.bold())
                    Text("关系：\(frame.relationship) · 语气：\(frame.tone)").font(.caption2).foregroundStyle(.secondary)
                }.padding(8).background(.blue.opacity(0.07), in: RoundedRectangle(cornerRadius: 9))
            }
            if !response.naturalnessPoints.isEmpty {
                Text("为什么更自然").font(.subheadline.bold())
                ForEach(response.naturalnessPoints.prefix(showingDetails ? 10 : 3)) { point in
                    VStack(alignment: .leading, spacing: 3) {
                        Text(point.part).font(.subheadline.weight(.semibold)).foregroundStyle(.blue)
                        Text(point.explanationChinese).font(.subheadline).foregroundStyle(.secondary)
                    }
                }
            }
            if showingDetails {
                if let alternative = response.alternative {
                    Text("另一种说法").font(.subheadline.bold())
                    Text(alternative).textSelection(.enabled)
                }
                if !response.examples.isEmpty {
                    Text("例句").font(.subheadline.bold())
                    ForEach(response.examples, id: \.self) { Text("• \($0)").font(.subheadline) }
                }
                if let points = response.learningPoints, !points.isEmpty {
                    Text("本轮语言点").font(.subheadline.bold())
                    ForEach(points) { point in
                        Text(point.title).font(.subheadline.weight(.semibold)).foregroundStyle(.blue)
                        Text(point.explanationChinese).font(.subheadline).foregroundStyle(.secondary)
                    }
                }
                if let trace = response.skillTrace, !trace.isEmpty {
                    Text("Skills：\(trace.map(\.name).joined(separator: " → "))").font(.caption2).foregroundStyle(.secondary)
                }
                if let metrics = response.metrics {
                    Text("模型 \(metrics.model ?? "unknown") · 后端 \(metrics.totalMs ?? 0)ms").font(.caption2).foregroundStyle(.secondary)
                }
            }
            if response.alternative != nil || !response.examples.isEmpty || !(response.learningPoints ?? []).isEmpty || !(response.skillTrace ?? []).isEmpty {
                Button(showingDetails ? "收起" : "查看详细解释") { showingDetails.toggle() }.font(.footnote)
            }
            if !response.suggestedActions.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        ForEach(response.suggestedActions, id: \.self) { suggestion in
                            Button(suggestion) { action(suggestion) }
                                .buttonStyle(.bordered).controlSize(.small)
                        }
                    }
                }
            }
            HStack {
                Text("这个回答有帮助吗？").font(.caption).foregroundStyle(.secondary)
                Spacer()
                Button { rate(5) } label: { Image(systemName: "hand.thumbsup") }
                Button { rate(1) } label: { Image(systemName: "hand.thumbsdown") }
            }
        }
    }
}

private struct VoiceComposerView: View {
    @ObservedObject var viewModel: ConversationViewModel
    @ObservedObject var speechRecognizer: SpeechRecognizer
    @State private var text = ""
    @FocusState private var isEditorFocused: Bool

    var body: some View {
        VStack(spacing: 8) {
            if speechRecognizer.isRecording { Text("正在聆听，点击停止后可修改…").font(.caption).foregroundStyle(.secondary) }
            HStack(spacing: 10) {
                TextField("输入中文、英文或中英混合…", text: $text, axis: .vertical)
                    .lineLimit(1...4).textFieldStyle(.roundedBorder).focused($isEditorFocused)
                    .disabled(speechRecognizer.isRecording)
                if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
                    Button {
                        viewModel.sendText(text)
                        text = ""
                    } label: { Image(systemName: "arrow.up.circle.fill").font(.title) }
                    .disabled(viewModel.isThinking)
                }
                Button {
                    viewModel.toggleRecording { transcript in
                        text = transcript
                        isEditorFocused = true
                    }
                } label: {
                    Image(systemName: speechRecognizer.isRecording ? "stop.circle.fill" : "mic.circle.fill")
                        .font(.system(size: 38)).foregroundStyle(speechRecognizer.isRecording ? .red : .blue)
                }
                .disabled(viewModel.isThinking)
                .accessibilityLabel(speechRecognizer.isRecording ? "停止语音输入" : "开始语音输入")
            }
        }
        .onChange(of: speechRecognizer.transcript) { latest in
            if speechRecognizer.isRecording { text = latest }
        }
        .padding(.horizontal).padding(.vertical, 10)
        .background(.ultraThinMaterial)
    }
}
