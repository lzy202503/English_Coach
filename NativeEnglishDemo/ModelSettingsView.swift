import SwiftUI

struct ModelSettingsView: View {
    @Environment(\.dismiss) private var dismiss
    @ObservedObject var configuration: ModelConfiguration
    @Binding var automaticPlayback: Bool
    @Binding var automaticVoiceSend: Bool
    @State private var isTesting = false
    @State private var testResult: String?

    var body: some View {
        NavigationStack {
            Form {
                Section("口语教练") {
                    Toggle("回答后自动朗读", isOn: $automaticPlayback)
                    Toggle("语音结束后自动发送", isOn: $automaticVoiceSend)
                    Text(automaticVoiceSend ? "停止录音后立即请求教练回答。" : "推荐：语音先转成可编辑文字，确认或修改后再发送。")
                        .font(.footnote).foregroundStyle(.secondary)
                    Text("自动朗读模型标记的重点英文；必要的中文澄清也可朗读。开始下一次录音时会自动停止播放。")
                        .font(.footnote).foregroundStyle(.secondary)
                }
                Section("连接方式") {
                    Picker("模式", selection: $configuration.mode) {
                        ForEach(ModelConfiguration.Mode.allCases) { Text($0.rawValue).tag($0) }
                    }
                    .pickerStyle(.segmented)
                }

                if configuration.mode != .mock {
                    Section("模型服务") {
                        TextField("API Base URL", text: $configuration.baseURL)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .keyboardType(.URL)
                        Text(configuration.mode == .backend
                             ? "填写本项目 Skill 后端根地址，例如 http://127.0.0.1:8787；客户端会调用 /v1/coach。"
                             : "可填到供应商 /v1，也可填写完整的 /chat/completions 地址。")
                            .font(.caption).foregroundStyle(.secondary)
                        if configuration.mode == .direct {
                            TextField("模型名称", text: $configuration.model)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                            SecureField("API Key", text: $configuration.apiKey)
                                .textInputAutocapitalization(.never)
                                .autocorrectionDisabled()
                        }
                    }

                    Section {
                        Button {
                            Task { await testConnection() }
                        } label: {
                            if isTesting { ProgressView() } else { Text("测试连接") }
                        }
                        .disabled(isTesting || configuration.validationMessage != nil)
                        if let message = configuration.validationMessage {
                            Text(message).font(.footnote).foregroundStyle(.orange)
                        }
                        if let testResult { Text(testResult).font(.footnote) }
                    }
                }

                Section("安全说明") {
                    Text(configuration.mode == .direct
                         ? "开发直连会从 iPhone 直接调用模型供应商。Key 保存在 Keychain，但发布版本仍可能被提取或滥用；正式上线请切换到业务后端模式。"
                         : "业务后端模式不会把模型供应商的 API Key 存在 iPhone 中。")
                        .font(.footnote)
                        .foregroundStyle(configuration.mode == .direct ? .orange : .secondary)
                }
            }
            .navigationTitle("模型配置")
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button("完成") { dismiss() } } }
        }
    }

    @MainActor
    private func testConnection() async {
        if let message = configuration.validationMessage { testResult = message; return }
        isTesting = true
        defer { isTesting = false }
        do {
            let service = try RewriteServiceFactory.make(configuration)
            let response = try await service.rewrite(.init(
                transcript: "你好，我想确认一下明天的会议。",
                tone: .conversational,
                history: []
            ))
            testResult = "连接成功：\(response.naturalEnglish ?? response.coachReplyChinese)"
        } catch {
            testResult = "连接失败：\(error.localizedDescription)"
        }
    }
}
