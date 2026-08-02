import AVFoundation

@MainActor
final class SpeechPlayer {
    private let synthesizer = AVSpeechSynthesizer()

    func speak(_ segments: [SpokenSegment]) {
        stop()
        for segment in segments where !segment.text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            let utterance = AVSpeechUtterance(string: segment.text)
            utterance.voice = AVSpeechSynthesisVoice(language: segment.language)
            utterance.rate = segment.language.hasPrefix("en") ? 0.46 : 0.50
            synthesizer.speak(utterance)
        }
    }

    func speakEnglish(_ text: String) {
        speak([SpokenSegment(language: "en-US", text: text)])
    }

    func stop() {
        synthesizer.stopSpeaking(at: .immediate)
    }
}
