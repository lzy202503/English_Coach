import SwiftUI

struct CapsuleListView: View {
    @ObservedObject var store: CapsuleStore
    let practice: (ScenarioCapsule) -> Void
    let transfer: (ScenarioCapsule) -> Void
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
                        NavigationLink { CapsuleDetailView(store: store, capsuleID: capsule.id, practice: practice, transfer: transfer, speak: speak) } label: {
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
    let transfer: (ScenarioCapsule) -> Void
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
                        Button { practice(capsule) } label: { Label("开始三轮变式演练", systemImage: "play.fill").frame(maxWidth: .infinity) }.buttonStyle(.borderedProminent)
                        Button("换一个条件，练习迁移") { transfer(capsule) }.buttonStyle(.bordered)
                        Button("我已经在真实交流中用过") { recordingUse = true }.buttonStyle(.borderless)
                    }
                    ManualCard("可复用语言点") { ForEach(capsule.learningPoints, id: \.self) { Text("• \($0)") } }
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
            Button("改做三轮变式演练") { practice(capsule) }.font(.footnote)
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
