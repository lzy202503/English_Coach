import Foundation
import Combine
import Security

@MainActor
final class ModelConfiguration: ObservableObject {
    enum Mode: String, CaseIterable, Identifiable {
        case mock = "Mock"
        case direct = "开发直连"
        case backend = "Skill 后端"
        var id: String { rawValue }
    }

    @Published var mode: Mode {
        didSet { defaults.set(mode.rawValue, forKey: Keys.mode) }
    }
    @Published var baseURL: String {
        didSet { defaults.set(baseURL, forKey: Keys.baseURL) }
    }
    @Published var model: String {
        didSet { defaults.set(model, forKey: Keys.model) }
    }
    @Published var apiKey: String {
        didSet { try? keychain.save(apiKey) }
    }

    private let defaults = UserDefaults.standard
    private let keychain = APIKeyKeychain()

    init() {
        mode = Mode(rawValue: defaults.string(forKey: Keys.mode) ?? "") ?? .mock
        baseURL = defaults.string(forKey: Keys.baseURL) ?? "https://api.example.com/v1"
        model = defaults.string(forKey: Keys.model) ?? "model-name"
        apiKey = (try? keychain.load()) ?? ""
    }

    var validationMessage: String? {
        guard mode != .mock else { return nil }
        guard let url = URL(string: normalizedBaseURL), url.scheme == "https" || (mode == .backend && ["127.0.0.1", "localhost"].contains(url.host ?? "")) else {
            return "请输入 HTTPS 地址；本机 Skill 后端可使用 127.0.0.1 或 localhost。"
        }
        if mode == .direct && apiKey.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return "开发直连模式必须填写 API Key。"
        }
        if mode == .direct && model.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            return "请填写模型名称。"
        }
        return nil
    }

    var normalizedBaseURL: String {
        baseURL.trimmingCharacters(in: .whitespacesAndNewlines).trimmingCharacters(in: CharacterSet(charactersIn: "/"))
    }

    var normalizedAPIKey: String {
        apiKey.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private enum Keys {
        static let mode = "model.mode"
        static let baseURL = "model.baseURL"
        static let model = "model.name"
    }
}

private struct APIKeyKeychain {
    private let service = "com.example.NativeEnglishDemo"
    private let account = "llm-api-key"

    func save(_ value: String) throws {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account
        ]
        SecItemDelete(query as CFDictionary)
        guard !value.isEmpty else { return }
        var item = query
        item[kSecValueData as String] = Data(value.utf8)
        // Source: https://developer.apple.com/documentation/security/ksecattraccessiblewhenunlockedthisdeviceonly
        item[kSecAttrAccessible as String] = kSecAttrAccessibleWhenUnlockedThisDeviceOnly
        let status = SecItemAdd(item as CFDictionary, nil)
        guard status == errSecSuccess else { throw KeychainError.status(status) }
    }

    func load() throws -> String {
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: service,
            kSecAttrAccount as String: account,
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne
        ]
        var result: CFTypeRef?
        let status = SecItemCopyMatching(query as CFDictionary, &result)
        if status == errSecItemNotFound { return "" }
        guard status == errSecSuccess, let data = result as? Data,
              let value = String(data: data, encoding: .utf8) else {
            throw KeychainError.status(status)
        }
        return value
    }
}

private enum KeychainError: Error {
    case status(OSStatus)
}
