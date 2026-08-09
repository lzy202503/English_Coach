import SwiftUI

struct CapsuleListView: View {
    @ObservedObject var store: CapsuleStore
    let practice: (ScenarioCapsule) -> Void
    let practiceFromNode: (ScenarioCapsule, DialogueNode) -> Void
    let transfer: (ScenarioCapsule) -> Void
    let recall: (ScenarioCapsule) -> Void
    let speak: (String) -> Void
    @State private var query = ""

    private var filtered: [ScenarioCapsule] {
        guard !query.isEmpty else { return store.capsules }
        return store.capsules.filter { capsule in
            ([capsule.title, capsule.summary, capsule.goal] + capsule.tags).contains { $0.localizedCaseInsensitiveContains(query) }
        }
    }

    var body: some View {
        NavigationStack {
            Group {
                if filtered.isEmpty {
                    ContentUnavailableCapsules(searching: !query.isEmpty)
                } else {
                    List(filtered) { capsule in
                        NavigationLink { CapsuleDetailView(store: store, capsuleID: capsule.id, practice: practice, practiceFromNode: practiceFromNode, transfer: transfer, recall: recall, speak: speak) } label: {
                            HStack(spacing: 12) {
                                Image(systemName: "person.2.wave.2.fill").foregroundStyle(.blue).frame(width: 42, height: 42).background(.blue.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
                                VStack(alignment: .leading, spacing: 4) {
                                    Text(capsule.title).font(.headline)
                                    Text(capsule.summary).font(.subheadline).foregroundStyle(.secondary).lineLimit(2)
                                    Text("\(capsule.effectiveStage.label) · 下一步：\(capsule.nextAction)").font(.caption).foregroundStyle(.blue).lineLimit(2)
                                }
                            }.padding(.vertical, 4)
                        }
                    }.listStyle(.insetGrouped)
                }
            }
            .navigationTitle("场景胶囊")
            .searchable(text: $query, prompt: "搜索场景、目标或表达")
        }
    }
}

private struct ContentUnavailableCapsules: View {
    let searching: Bool
    var body: some View {
        VStack(spacing: 12) {
            Image(systemName: searching ? "magnifyingglass" : "books.vertical.fill").font(.system(size: 44)).foregroundStyle(.blue)
            Text(searching ? "没有匹配的场景" : "完成一个真实场景后生成第一颗胶囊").font(.headline)
            Text("胶囊既是可查看的沟通手册，也是实战演练入口。").foregroundStyle(.secondary).multilineTextAlignment(.center)
        }.padding()
    }
}

private struct CapsuleDetailView: View {
    @ObservedObject var store: CapsuleStore
    let capsuleID: UUID
    let practice: (ScenarioCapsule) -> Void
    let practiceFromNode: (ScenarioCapsule, DialogueNode) -> Void
    let transfer: (ScenarioCapsule) -> Void
    let recall: (ScenarioCapsule) -> Void
    let speak: (String) -> Void
    @Environment(\.dismiss) private var dismiss
    @State private var deleting = false
    @State private var recordingUse = false
    @State private var useNote = ""

    private var capsule: ScenarioCapsule? { store.capsules.first { $0.id == capsuleID } }

    var body: some View {
        ScrollView {
            if let capsule {
                VStack(spacing: 14) {
                    ManualCard("场景目标") { Text(capsule.summary); InfoRow("关系", capsule.relationship); InfoRow("目标", capsule.goal); InfoRow("策略", capsule.strategy) }
                    ManualCard("马上要用") {
                        Text("先选一句能直接说出口的表达。").font(.caption).foregroundStyle(.secondary)
                        ForEach(Array(capsule.expressions.prefix(3).enumerated()), id: \.offset) { index, expression in
                            Text(index == 0 ? "自然版" : index == 1 ? "更温和" : "更坚定").font(.caption).foregroundStyle(.blue)
                            Text(expression).font(.title3.weight(.semibold)).textSelection(.enabled)
                            Button { speak(expression) } label: { Label("听一遍", systemImage: "speaker.wave.2.fill") }.buttonStyle(.borderless)
                            if index < min(2, capsule.expressions.count - 1) { Divider() }
                        }
                        if let point = capsule.learningPoints.first { Text("关键区别：\(point)").font(.caption).foregroundStyle(.secondary) }
                    }
                    ManualCard("我想练会") {
                        InfoRow("当前能力", capsule.effectiveStage.label)
                        Text("下一步只练一件事：\(capsule.nextAction)").foregroundStyle(.secondary)
                        Button { practice(capsule) } label: { Label("进入实战小剧场", systemImage: "theatermasks.fill").frame(maxWidth: .infinity) }.buttonStyle(.borderedProminent)
                        NavigationLink { BranchTreeView(store: store, capsuleID: capsule.id, practiceFromNode: practiceFromNode) } label: { Label("查看剧情分支（\(capsule.effectiveNodes.filter(\.isKeyNode).count)个关键点）", systemImage: "point.3.connected.trianglepath.dotted") }
                        NavigationLink { GrowingHandbookView(capsule: capsule, speak: speak, recall: recall, practiceFromNode: practiceFromNode, transfer: transfer) } label: { Label("打开自生长沟通手册", systemImage: "book.pages") }
                        Button("换一个条件，练习迁移") { transfer(capsule) }.buttonStyle(.bordered)
                        Button("我已经在真实交流中用过") { recordingUse = true }.buttonStyle(.borderless)
                    }
                    ManualCard("可复用语言点") { ForEach(capsule.learningPoints, id: \.self) { Text("• \($0)") } }
                    if let notes = capsule.scenePathNotes, !notes.isEmpty { ManualCard("剧情规划") { ForEach(notes.suffix(12), id: \.self) { Text("• \($0)").font(.caption) } } }
                    if !capsule.tags.isEmpty { ManualCard("标签") { Text(capsule.tags.joined(separator: " · ")).foregroundStyle(.secondary) } }
                    Button(role: .destructive) { deleting = true } label: { Text("删除胶囊").frame(maxWidth: .infinity) }.buttonStyle(.bordered)
                }.padding()
            }
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle(capsule?.title ?? "胶囊详情")
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog("删除这个场景胶囊？", isPresented: $deleting, titleVisibility: .visible) {
            Button("删除", role: .destructive) { store.delete(capsuleID); dismiss() }
            Button("取消", role: .cancel) {}
        } message: { Text("删除后只能通过之前导出的 JSON 恢复。") }
        .alert("记录一次真实使用", isPresented: $recordingUse) {
            TextField("结果或困难（可选）", text: $useNote)
            Button("确认记录") { store.recordEvidence(capsuleID, activity: "realWorldUse", passed: true, summary: useNote.isEmpty ? "用户确认已在真实交流中使用" : useNote) }
            Button("取消", role: .cancel) {}
        }
    }
}

struct ReviewCenterView: View {
    @ObservedObject var store: CapsuleStore
    @ObservedObject var configuration: ModelConfiguration
    let practice: (ScenarioCapsule) -> Void
    let recall: (ScenarioCapsule, String) -> Void

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 14) {
                    ManualCard("今天练什么") {
                        InfoRow("待复习", "\(store.dueCapsules().count)")
                        Text("每次只取一个薄弱场景：先主动回忆，再由教练判断是否保留原意、是否得体。点击查看答案或自我打分不会提升能力状态。")
                            .font(.caption).foregroundStyle(.secondary)
                    }
                    if store.dueCapsules().isEmpty {
                        Text("今天的复习已经完成 🎉").font(.headline).padding(.vertical, 60)
                    } else {
                        ForEach(store.dueCapsules()) { capsule in ReviewCard(capsule: capsule, practice: practice, recall: recall) }
                    }
                }.padding()
            }.background(Color(.systemGroupedBackground)).navigationTitle("今日复习")
        }
    }
}

private struct ReviewCard: View {
    let capsule: ScenarioCapsule
    let practice: (ScenarioCapsule) -> Void
    let recall: (ScenarioCapsule, String) -> Void

    var body: some View {
        ManualCard(capsule.title) {
            Text("目标：\(capsule.goal)").foregroundStyle(.secondary)
            Text("先不看答案，用英文说出你会怎么表达。").fontWeight(.medium)
            Button { recall(capsule, "") } label: { Label("开始回忆（语音或文字）", systemImage: "mic.fill") }.buttonStyle(.borderedProminent)
            Button("改做至少五轮情境演练") { practice(capsule) }.font(.footnote)
        }
    }
}

struct ProfileHubView: View {
    @ObservedObject var store: CapsuleStore
    let openSettings: () -> Void
    let openMetrics: () -> Void
    let openAutomatic: () -> Void
    let openManual: () -> Void
    @State private var exportURL: URL?

    var body: some View {
        NavigationStack {
            List {
                Section("学习者设置") {
                    Picker("当前水平", selection: Binding(get: { store.profile.level }, set: { var value = store.profile; value.level = $0; store.updateProfile(value) })) {
                        ForEach(["A1-A2", "A2-B1", "B1-B2", "B2-C1"], id: \.self) { Text($0) }
                    }
                    Picker("英语偏好", selection: Binding(get: { store.profile.englishVariant }, set: { var value = store.profile; value.englishVariant = $0; store.updateProfile(value) })) {
                        Text("美式英语").tag("美式英语"); Text("英式英语").tag("英式英语")
                    }
                }
                Section("模型与体验") {
                    Button(action: openSettings) { SettingsRow("模型配置", "gearshape") }
                    Button(action: openMetrics) { SettingsRow("运行指标与导出", "chart.bar.xaxis") }
                }
                Section("开发者与评测") {
                    Button(action: openAutomatic) { SettingsRow("自动测评", "checkmark.circle") }
                    Button(action: openManual) { SettingsRow("人工真机测试", "person.crop.circle.badge.checkmark") }
                }
                Section("个人知识库") {
                    LabeledContent("场景胶囊", value: "\(store.capsules.count)")
                    if let exportURL { ShareLink(item: exportURL) { Label("分享知识库 JSON", systemImage: "square.and.arrow.up") } }
                    else Button { exportURL = try? store.exportURL() } label: { Label("准备导出知识库", systemImage: "doc.badge.gearshape") }
                    Text("导出包含你的场景和表达，仅分享给可信人员。原始录音不会被保存。").font(.caption).foregroundStyle(.secondary)
                }
            }.navigationTitle("我的")
        }
    }
}

private struct SettingsRow: View {
    let title: String; let icon: String
    init(_ title: String, _ icon: String) { self.title = title; self.icon = icon }
    var body: some View { HStack { Label(title, systemImage: icon); Spacer(); Image(systemName: "chevron.right").foregroundStyle(.tertiary) } }
}

private struct ManualCard<Content: View>: View {
    let title: String; @ViewBuilder let content: () -> Content
    init(_ title: String, @ViewBuilder content: @escaping () -> Content) { self.title = title; self.content = content }
    var body: some View { VStack(alignment: .leading, spacing: 10) { Text(title).font(.headline); content() }.frame(maxWidth: .infinity, alignment: .leading).padding().background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 16)) }
}

private struct InfoRow: View {
    let label: String; let value: String
    init(_ label: String, _ value: String) { self.label = label; self.value = value }
    var body: some View { HStack { Text(label); Spacer(); Text(value).foregroundStyle(.secondary).multilineTextAlignment(.trailing) } }
}

struct SceneSetupView: View {
    @ObservedObject var viewModel: ConversationViewModel
    let cancel: () -> Void
    @State private var definition: SceneDefinition
    @State private var editing = false

    init(viewModel: ConversationViewModel, cancel: @escaping () -> Void) {
        self.viewModel = viewModel
        self.cancel = cancel
        _definition = State(initialValue: viewModel.theaterDefinition ?? SceneDefinition(
            background: "", roleName: "对话对象", relationship: "", userGoal: "", roleGoal: "",
            initialStance: "谨慎", hiddenFacts: [], maxTurns: 8
        ))
    }

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                HStack { Button(action: cancel) { Image(systemName: "chevron.left") }; Text("小剧场预告").font(.headline); Spacer() }
                ManualCard("这次小剧场") {
                    Text(definition.background).fontWeight(.semibold)
                    InfoRow("你和谁练", "\(definition.roleName) · \(definition.relationship)")
                    InfoRow("你的目标", definition.userGoal)
                    InfoRow("角色立场", definition.initialStance)
                    Text("最长 \(definition.maxTurns) 轮；目标达成、明确失败或剧情自然收束时会提前结束。").font(.caption2).foregroundStyle(.secondary)
                    Button(editing ? "收起场景设置" : "需要时修改场景设置") { editing.toggle() }.font(.footnote)
                    if editing {
                        Text("只需修改真正影响剧情的内容。").font(.caption).foregroundStyle(.secondary)
                        TextField("背景", text: $definition.background, axis: .vertical).textFieldStyle(.roundedBorder)
                        TextField("AI扮演", text: $definition.roleName).textFieldStyle(.roundedBorder)
                        TextField("你们的关系", text: $definition.relationship).textFieldStyle(.roundedBorder)
                        TextField("你的沟通目标", text: $definition.userGoal, axis: .vertical).textFieldStyle(.roundedBorder)
                        TextField("角色自己的目标", text: $definition.roleGoal, axis: .vertical).textFieldStyle(.roundedBorder)
                        TextField("角色初始态度", text: $definition.initialStance).textFieldStyle(.roundedBorder)
                    }
                }
                Text("选择这一次怎么练").font(.title3.bold()).frame(maxWidth: .infinity, alignment: .leading)
                ForEach(RehearsalMode.allCases) { mode in
                    Button { viewModel.updateTheaterDefinition(definition); viewModel.startTheater(mode) } label: {
                        HStack(spacing: 14) {
                            Image(systemName: mode == .immersion ? "theatermasks.fill" : "graduationcap.fill").font(.title2)
                            VStack(alignment: .leading, spacing: 3) { Text(mode.label).font(.headline); Text(mode.subtitle).font(.caption).foregroundStyle(.secondary) }
                            Spacer(); Image(systemName: "chevron.right")
                        }
                        .padding().background(mode == .immersion ? Color.blue.opacity(0.08) : Color.orange.opacity(0.09), in: RoundedRectangle(cornerRadius: 18))
                    }.buttonStyle(.plain)
                }
                Text("每次进入都重新选择；演练中可以切换，不会清空剧情。").font(.caption2).foregroundStyle(.secondary)
            }.padding()
        }
        .background(Color(.systemGroupedBackground))
        .onChange(of: definition) { viewModel.updateTheaterDefinition($0) }
    }
}

struct SceneTheaterView: View {
    @ObservedObject var viewModel: ConversationViewModel
    let close: () -> Void
    @State private var text = ""
    @FocusState private var focused: Bool

    var body: some View {
        VStack(spacing: 0) {
            if let capsule = viewModel.activeTheaterCapsule {
                VStack(spacing: 8) {
                    HStack {
                        Button(action: close) { Image(systemName: "chevron.left") }
                        VStack(alignment: .leading) { Text("你和\(viewModel.rehearsalState?.role ?? capsule.effectiveSceneDefinition.roleName)").font(.headline); Text("目标：\(viewModel.rehearsalState?.goal ?? capsule.goal)").font(.caption).foregroundStyle(.secondary).lineLimit(2) }
                        Spacer(); Button("结束并复盘") { viewModel.endTheater() }.font(.caption)
                    }
                    Picker("演练模式", selection: Binding(get: { viewModel.theaterMode }, set: viewModel.switchTheaterMode)) {
                        ForEach(RehearsalMode.allCases) { Text($0.label).tag($0) }
                    }.pickerStyle(.segmented)
                }.padding().background(Color(.systemBackground))

                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(spacing: 12) {
                            Text("\(capsule.effectiveSceneDefinition.background)\n角色初始态度：\(capsule.effectiveSceneDefinition.initialStance)")
                                .font(.caption).foregroundStyle(.secondary).frame(maxWidth: .infinity, alignment: .leading)
                                .padding().background(Color.yellow.opacity(0.12), in: RoundedRectangle(cornerRadius: 14))
                            ForEach(viewModel.messages.filter { !($0.role == .user && ($0.text.contains("SCENE_START") || $0.text.contains("SCENE_END"))) }) { message in
                                theaterMessage(message, capsule: capsule).id(message.id)
                            }
                            if viewModel.isThinking { HStack { ProgressView(); Text("角色正在回应…") }.frame(maxWidth: .infinity, alignment: .leading) }
                            if let last = capsule.effectiveNodes.last, !viewModel.theaterCompleted {
                                Button("标记上一轮，稍后从这里重练") { viewModel.markLastNodeForReplay(capsuleID: capsule.id, nodeID: last.id) }.font(.caption)
                            }
                            if viewModel.theaterCompleted {
                                ManualCard("本次小剧场已收束") {
                                    Text(viewModel.rehearsalState?.endingDecision?.reason ?? "现在可以查看剧情路线和完整语言复盘。")
                                    if let report = viewModel.rehearsalState?.debriefReport {
                                        Text(report.outcome).font(.headline)
                                        Text(report.outcomeReason).font(.caption).foregroundStyle(.secondary)
                                        ForEach(report.whatWorked, id: \.self) { Text("✓ \($0)") }
                                        if !report.bestLine.isEmpty { Text("最佳表达：\(report.bestLine)").fontWeight(.semibold) }
                                        if !report.priorityCorrection.isEmpty { Text("优先改进：\(report.priorityCorrection)"); Text(report.improvedLine).foregroundStyle(.blue) }
                                        if let task = report.nextTask { Text("下一步：\(task.prompt)").font(.caption).foregroundStyle(.blue) }
                                    }
                                    Button("完成并返回") { close() }.buttonStyle(.borderedProminent)
                                }
                            }
                        }.padding()
                    }
                    .onChange(of: viewModel.messages.count) { _ in if let id = viewModel.messages.last?.id { withAnimation { proxy.scrollTo(id, anchor: .bottom) } } }
                }
                if !viewModel.theaterCompleted {
                    HStack(spacing: 8) {
                        TextField("用英语回应角色…", text: $text, axis: .vertical).lineLimit(1...4).textFieldStyle(.roundedBorder).focused($focused)
                        Button { viewModel.toggleRecording { transcript in text = transcript; focused = true } } label: { Image(systemName: viewModel.speechRecognizer.isRecording ? "stop.circle.fill" : "mic.circle.fill").font(.title2) }
                        Button { viewModel.sendText(text); text = "" } label: { Image(systemName: "arrow.up.circle.fill").font(.title2) }.disabled(text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty || viewModel.isThinking)
                    }.padding().background(Color(.systemBackground))
                    .onChange(of: viewModel.speechRecognizer.transcript) { if viewModel.speechRecognizer.isRecording { text = $0 } }
                }
            }
        }.background(Color(.systemGroupedBackground))
    }

    @ViewBuilder private func theaterMessage(_ message: ConversationMessage, capsule: ScenarioCapsule) -> some View {
        if message.role == .user {
            HStack { Spacer(minLength: 54); Text(message.text).padding(13).background(Color.blue, in: RoundedRectangle(cornerRadius: 18)).foregroundStyle(.white) }
        } else if let update = message.response?.rehearsalUpdate {
            VStack(alignment: .leading, spacing: 8) {
                if let reply = update.aiTurn, !reply.isEmpty {
                    VStack(alignment: .leading, spacing: 5) {
                        Text(capsule.effectiveSceneDefinition.roleName).font(.caption).foregroundStyle(.secondary)
                        Text(reply).font(.body)
                        Text("态度：\(update.sceneState?.stance ?? "保持设定") · 第\(update.turn ?? 0)个有效回合").font(.caption2).foregroundStyle(.secondary)
                    }.padding(14).background(Color(.secondarySystemGroupedBackground), in: RoundedRectangle(cornerRadius: 18))
                }
                if viewModel.theaterMode == .coached, let feedback = update.coachFeedback {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("教练提示 · \(feedback.category)").font(.caption.bold()).foregroundStyle(.blue)
                        if feedback.improved != feedback.original { Text(feedback.improved).fontWeight(.semibold) }
                        Text(feedback.explanationChinese).font(.caption).foregroundStyle(.secondary)
                    }.padding(12).background(Color.blue.opacity(0.08), in: RoundedRectangle(cornerRadius: 14))
                }
                if update.endingDecision?.status == "softLimit" {
                    ManualCard("已完成8个有效回合") {
                        Text("你可以继续让剧情发展，或现在结束并生成集中复盘。")
                        Button("继续彩排") { viewModel.continuePastSoftLimit() }.buttonStyle(.borderedProminent)
                        Button("结束并复盘") { viewModel.endTheater() }.buttonStyle(.bordered)
                    }
                }
            }.frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

struct BranchTreeView: View {
    @ObservedObject var store: CapsuleStore
    let capsuleID: UUID
    let practiceFromNode: (ScenarioCapsule, DialogueNode) -> Void
    @State private var selectedNode: DialogueNode?
    @State private var scale: CGFloat = 1
    @State private var committedScale: CGFloat = 1
    @State private var comparison: BranchComparison?

    private var capsule: ScenarioCapsule? { store.capsules.first(where: { $0.id == capsuleID }) }

    var body: some View {
        Group {
            if let capsule, !capsule.effectiveNodes.isEmpty {
                let nodes = capsule.effectiveNodes.sorted {
                    if $0.turn != $1.turn { return $0.turn < $1.turn }
                    return $0.createdAt < $1.createdAt
                }
                let lanes = Array(Set(nodes.map(\.branchId))).sorted()
                let positions = Dictionary(uniqueKeysWithValues: nodes.enumerated().map { index, node in
                    (node.id, CGPoint(x: 28 + CGFloat(lanes.firstIndex(of: node.branchId) ?? 0) * 230, y: 28 + CGFloat(index) * 150))
                })
                ScrollView([.horizontal, .vertical]) {
                    ZStack(alignment: .topLeading) {
                        Canvas { context, _ in
                            for node in nodes {
                                guard let parentID = node.parentNodeId, let parent = positions[parentID], let child = positions[node.id] else { continue }
                                var path = Path(); path.move(to: CGPoint(x: parent.x + 100, y: parent.y + 96)); path.addLine(to: CGPoint(x: child.x + 100, y: child.y))
                                context.stroke(path, with: .color(.secondary.opacity(0.55)), lineWidth: 2)
                            }
                        }
                        ForEach(nodes) { node in
                            let point = positions[node.id] ?? .zero
                            Button { selectedNode = node } label: {
                                VStack(alignment: .leading, spacing: 4) {
                                    Text("第\(node.turn)轮 · \(node.branchId == "main" ? "主路线" : "新分支")").font(.caption2.bold()).foregroundStyle(.blue)
                                    Text(node.userText).font(.subheadline.bold()).lineLimit(2)
                                    Text("→ \(node.sceneState.stance)").font(.caption).foregroundStyle(.secondary).lineLimit(1)
                                    if node.isKeyNode { Text("关键练习点").font(.caption2).foregroundStyle(.orange) }
                                }.frame(width: 176, alignment: .leading).padding(12).background(node.isKeyNode ? Color.orange.opacity(0.12) : Color(.secondarySystemBackground), in: RoundedRectangle(cornerRadius: 16))
                            }.buttonStyle(.plain).offset(x: point.x, y: point.y)
                        }
                    }
                    .frame(width: max(390, CGFloat(lanes.count) * 230 + 50), height: max(600, CGFloat(nodes.count) * 150 + 80), alignment: .topLeading)
                    .scaleEffect(scale, anchor: .topLeading)
                    // iOS 16 compatibility. Apple deprecates MagnificationGesture in favor of
                    // MagnifyGesture on newer deployment targets: https://developer.apple.com/documentation/swiftui/magnificationgesture
                    .gesture(MagnificationGesture().onChanged { scale = min(1.8, max(0.65, committedScale * $0)) }.onEnded { _ in committedScale = scale })
                }
            } else {
                ContentUnavailableCapsules(searching: false)
            }
        }
        .navigationTitle("剧情分支")
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $selectedNode) { node in nodeSheet(node) }
    }

    @ViewBuilder private func nodeSheet(_ node: DialogueNode) -> some View {
        if let capsule {
            NavigationStack {
                ScrollView {
                    VStack(alignment: .leading, spacing: 12) {
                        Text("你说：\(node.userText)")
                        Text("\(capsule.effectiveSceneDefinition.roleName)：\(node.roleReply)").foregroundStyle(.secondary)
                        if let feedback = node.feedback { Text("推荐：\(feedback.improved)").foregroundStyle(.blue).fontWeight(.semibold); Text(feedback.explanationChinese).font(.caption).foregroundStyle(.secondary) }
                        if !node.keyReason.isEmpty { Text("为什么值得重练：\(node.keyReason)").font(.caption) }
                        ManualCard("其他可以尝试的说法") { ForEach(capsule.expressions.prefix(3), id: \.self) { Text("• \($0)") } }
                        Button("从这里重新回答") { selectedNode = nil; practiceFrom(capsule, node: node) }.buttonStyle(.borderedProminent)
                        let siblings = capsule.effectiveNodes.filter { $0.parentNodeId == node.parentNodeId }
                        if Set(siblings.map(\.branchId)).count >= 2 {
                            Button("比较同一节点的两条路线") { comparison = store.compareSiblingBranches(capsule.id, parentNodeID: node.parentNodeId) }.buttonStyle(.bordered)
                        }
                        if let comparison {
                            ManualCard("路线比较") {
                                Text(comparison.relationshipEffect)
                                Text(comparison.goalEffect)
                                Text("关键差异：\(comparison.keyDifference)").font(.caption)
                                Text("更适合当前目标：\(comparison.betterForCurrentGoal) · \(comparison.reason)").font(.caption).foregroundStyle(.blue)
                            }
                        }
                        Button("只改变一个条件做迁移") { selectedNode = nil; practiceFrom(capsule, node: node) }.buttonStyle(.bordered)
                    }.padding()
                }.navigationTitle("第\(node.turn)轮").navigationBarTitleDisplayMode(.inline)
            }
        }
    }

    private func practiceFrom(_ capsule: ScenarioCapsule, node: DialogueNode) {
        practiceFromNode(capsule, node)
    }
}

struct GrowingHandbookView: View {
    let capsule: ScenarioCapsule
    let speak: (String) -> Void
    let recall: (ScenarioCapsule) -> Void
    let practiceFromNode: (ScenarioCapsule, DialogueNode) -> Void
    let transfer: (ScenarioCapsule) -> Void
    @State private var recommended = false
    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                Picker("手册视图", selection: $recommended) { Text("我的实战").tag(false); Text("推荐范例").tag(true) }.pickerStyle(.segmented)
                if recommended {
                    ManualCard("优化后的参考对话") {
                        ForEach(capsule.effectiveHandbook.referenceDialogue.isEmpty ? capsule.expressions.flatMap { ["You: \($0)", "\(capsule.effectiveSceneDefinition.roleName): …"] } : capsule.effectiveHandbook.referenceDialogue, id: \.self) { Text($0) }
                    }
                } else {
                    handbookCard("剧情发展", capsule.effectiveHandbook.storyline, empty: "完成小剧场后自动整理剧情脉络。")
                    handbookCard("关键转折", capsule.effectiveHandbook.turningPoints, empty: "尚未形成关键分支。")
                    ManualCard("你的原话与优化") {
                        ForEach(capsule.effectiveNodes.suffix(8)) { node in
                            Text("你说：\(node.userText)").font(.caption)
                            if let feedback = node.feedback, feedback.improved != node.userText { Text("推荐：\(feedback.improved)").foregroundStyle(.blue).fontWeight(.semibold); Text(feedback.explanationChinese).font(.caption2).foregroundStyle(.secondary) }
                            HStack {
                                Button("听") { speak(node.feedback?.improved ?? node.userText) }
                                Button("从此重练") { practiceFromNode(capsule, node) }
                            }.font(.caption)
                            Divider()
                        }
                    }
                    handbookCard("可复用表达", Array(Set(capsule.effectiveHandbook.reusableExpressions + capsule.expressions)), empty: "暂无")
                    handbookCard("语言与应对策略", Array(Set(capsule.effectiveHandbook.languageNotes + capsule.effectiveHandbook.responseStrategies + capsule.learningPoints)), empty: "暂无")
                }
                ManualCard("下一次练什么") {
                    Text(capsule.nextTask?.prompt ?? "先隐藏答案主动回忆，再进入至少五轮情境应答。")
                    Button("主动回忆") { recall(capsule) }.buttonStyle(.borderedProminent)
                    Button("单变量迁移") { transfer(capsule) }.buttonStyle(.bordered)
                }
                Text("手册 v\(capsule.effectiveHandbook.version) · 所有新增内容都来自已保存的对话节点。").font(.caption2).foregroundStyle(.secondary)
            }.padding()
        }.background(Color(.systemGroupedBackground)).navigationTitle("沟通手册").navigationBarTitleDisplayMode(.inline)
    }

    private func handbookCard(_ title: String, _ values: [String], empty: String) -> some View {
        ManualCard(title) { ForEach(values.isEmpty ? [empty] : values, id: \.self) { Text("• \($0)") } }
    }
}
