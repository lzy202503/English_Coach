import AVFoundation
import Combine
import Speech

@MainActor
final class SpeechRecognizer: NSObject, ObservableObject {
    @Published private(set) var isRecording = false
    @Published private(set) var transcript = ""
    @Published private(set) var errorMessage: String?

    private let audioEngine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var hasInputTap = false
    private var receivedFinalResult = false

    func requestPermissions() async -> Bool {
        let microphoneGranted: Bool
        if #available(iOS 17.0, *) {
            microphoneGranted = await AVAudioApplication.requestRecordPermission()
        } else {
            microphoneGranted = await withCheckedContinuation { continuation in
                AVAudioSession.sharedInstance().requestRecordPermission { continuation.resume(returning: $0) }
            }
        }
        let speechStatus = await withCheckedContinuation { continuation in
            SFSpeechRecognizer.requestAuthorization { continuation.resume(returning: $0) }
        }
        if !microphoneGranted { errorMessage = "请在系统设置中允许麦克风权限。" }
        else if speechStatus != .authorized { errorMessage = "请在系统设置中允许语音识别权限。" }
        return microphoneGranted && speechStatus == .authorized
    }

    func start() async {
        guard await requestPermissions() else { return }
        cancel()
        transcript = ""
        receivedFinalResult = false

        // v1.0 hides language selection. Chinese is the primary locale for the target audience;
        // EVALUATION.md documents the multilingual ASR fallback still needed for production.
        guard let recognizer = SFSpeechRecognizer(locale: Locale(identifier: "zh-CN")), recognizer.isAvailable else {
            errorMessage = "当前设备暂时无法使用 Apple 语音识别。"
            return
        }

        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)

            let request = SFSpeechAudioBufferRecognitionRequest()
            request.shouldReportPartialResults = true
            request.addsPunctuation = true
            request.requiresOnDeviceRecognition = recognizer.supportsOnDeviceRecognition
            self.request = request

            let inputNode = audioEngine.inputNode
            let format = inputNode.outputFormat(forBus: 0)
            guard format.sampleRate > 0, format.channelCount > 0 else {
                throw SpeechError.noInput
            }
            inputNode.installTap(onBus: 0, bufferSize: 1_024, format: format) { buffer, _ in request.append(buffer) }
            hasInputTap = true

            task = recognizer.recognitionTask(with: request) { [weak self] result, error in
                Task { @MainActor in
                    if let result {
                        self?.transcript = result.bestTranscription.formattedString
                        self?.receivedFinalResult = result.isFinal
                    }
                    if let error, self?.isRecording == true {
                        self?.errorMessage = "识别失败：\(error.localizedDescription)"
                    }
                }
            }
            audioEngine.prepare()
            try audioEngine.start()
            isRecording = true
            errorMessage = nil
        } catch {
            cancel()
            errorMessage = "录音启动失败：\(error.localizedDescription)"
        }
    }

    func stopAndFinalize() async -> String {
        guard isRecording else { return transcript }
        stopAudioCapture()
        request?.endAudio()
        isRecording = false

        // Give Speech a bounded window to replace the latest partial result with its final result.
        for _ in 0..<30 where !receivedFinalResult && task != nil {
            try? await Task.sleep(for: .milliseconds(50))
        }
        let result = transcript.trimmingCharacters(in: .whitespacesAndNewlines)
        cancelRecognitionTask()
        return result
    }

    func cancel() {
        stopAudioCapture()
        cancelRecognitionTask()
        isRecording = false
    }

    private func stopAudioCapture() {
        if audioEngine.isRunning { audioEngine.stop() }
        if hasInputTap {
            audioEngine.inputNode.removeTap(onBus: 0)
            hasInputTap = false
        }
    }

    private func cancelRecognitionTask() {
        task?.cancel()
        task = nil
        request = nil
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }
}

private enum SpeechError: LocalizedError {
    case noInput
    var errorDescription: String? { "没有检测到可用的麦克风输入。" }
}
