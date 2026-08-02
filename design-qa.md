# Scene Launcher Design QA

- Source visual truth: `C:\Users\26290\.codex\generated_images\019faa30-ff81-7d63-8496-d98782ff7c25\exec-e0652992-8546-4d6d-bab2-f7083973f967.png`
- Implementation screenshot: `C:\Users\26290\Documents\Codex\2026-07-29\wo\outputs\NativeEnglishDemo\docs\audits\2026-08-02-scene-launcher\08-android-home-pass.png`
- Combined comparison: `C:\Users\26290\Documents\Codex\2026-07-29\wo\outputs\NativeEnglishDemo\docs\audits\2026-08-02-scene-launcher\09-reference-vs-android-final.png`
- State: empty conversation / scene launcher home
- Source pixels: 853 × 1844, representing a 390 × 844 mobile target
- Android pixels: 1080 × 2400 on the Pixel emulator, approximately 432 × 960 dp at density 2.5 including system bars
- Normalization: both captures were proportionally scaled to 1200 px content height and placed in one side-by-side comparison. Android status/navigation chrome was treated as platform-owned infrastructure.

## Findings

No actionable P0, P1, or P2 differences remain.

- Fonts and typography: Android uses its native Chinese sans-serif rather than the generated mock's inferred font. Weight, hierarchy, wrapping, and legibility preserve the selected design. This is an intentional platform-font substitution.
- Spacing and layout rhythm: headline, context cues, voice focal point, example, recent scene, and navigation follow the same order and comparable proportions. The Android system bars reduce the app-owned vertical area slightly without hiding persistent controls.
- Colors and visual tokens: warm paper background, near-black text, muted gray, cobalt action color, and low-opacity rings match the reference. Contrast is sufficient in the inspected state.
- Image and icon fidelity: the selected design contains no raster imagery. Platform-native Material icons are used consistently; no placeholder image or handcrafted SVG is present.
- Copy and content: core copy matches. “按住” was intentionally changed to truthful “点击” wording because the confirmed interaction is tap to start and tap to stop. The recent-scene subtitle uses an honest sample state until a real capsule exists.
- Affordances and accessibility: profile, voice, text input, example, recent scene, and four navigation targets expose platform semantics. Voice and text targets meet practical touch sizing.

Focused-region comparison was not required because all typography, icons, separators, and primary controls remained clearly readable in the normalized full-view comparison. The text-entry and post-send conversation states were inspected separately in `04-android-text-entry.png`, `05-android-conversation.png`, and `06-android-conversation-clear.png`.

## Comparison history

1. Initial comparison: the Material navigation selection indicator used a lavender default, which drifted from the cobalt reference (P2). Android status icons were initially low contrast before the theme update (P2).
2. Fixes: added explicit light system-bar appearance and cobalt navigation selection colors.
3. Post-fix evidence: `08-android-home-pass.png` and `09-reference-vs-android-final.png` show dark readable system icons and a cobalt active scene tab.

## Primary interactions tested

- Open the text-draft state from the scene launcher.
- Populate the editable draft from the example scenario.
- Send the draft through the existing coach service in Mock mode.
- Enter the scene conversation and receive the structured coach response.
- Display the explicit capsule-save confirmation rather than silently persisting memory.

## Residual test gap

The iOS SwiftUI implementation was kept structurally aligned and passed the repository's cross-platform static validator. It cannot be compiled or visually captured on this Windows host; final iOS SDK and device verification remains a Mac/Xcode release step.

final result: passed
