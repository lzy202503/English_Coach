"""Cross-platform static checks that do not require Xcode or Android Studio."""
from __future__ import annotations

import json
import plistlib
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
IOS = ROOT / "NativeEnglishDemo"
PBX = ROOT / "NativeEnglishDemo.xcodeproj" / "project.pbxproj"
SKILLS = ROOT / "server" / "skills"


def require(condition: bool, message: str) -> None:
    if not condition:
        raise AssertionError(message)


def check_json() -> None:
    for path in [ROOT / "server" / "contracts" / "coach-v2.schema.json", ROOT / "test-data" / "test_cases_v1.0.json", ROOT / "test-data" / "test_cases_v2.0_supplement.json"]:
        with path.open(encoding="utf-8") as handle:
            json.load(handle)


def check_skills() -> None:
    skills = sorted(path for path in SKILLS.iterdir() if path.is_dir())
    require(len(skills) == 22, f"expected 22 runtime skills, found {len(skills)}")
    required = ["SKILL.md", "references/rules.md", "schemas/input.schema.json", "schemas/output.schema.json", "examples/examples.json", "evals/cases.json"]
    for skill in skills:
        for relative in required:
            path = skill / relative
            require(path.is_file(), f"missing {path.relative_to(ROOT)}")
            if path.suffix == ".json":
                with path.open(encoding="utf-8") as handle:
                    json.load(handle)
        text = (skill / "SKILL.md").read_text(encoding="utf-8")
        require(text.startswith("---\n"), f"missing frontmatter in {skill.name}")


def check_ios_project() -> None:
    with (IOS / "Info.plist").open("rb") as handle:
        info = plistlib.load(handle)
    require(info.get("NSMicrophoneUsageDescription"), "iOS microphone purpose string missing")
    require(info.get("NSSpeechRecognitionUsageDescription"), "iOS speech purpose string missing")

    project = PBX.read_text(encoding="utf-8")
    swift_files = sorted(IOS.glob("*.swift"))
    for source in swift_files:
        require(project.count(f"/* {source.name} */") >= 2, f"{source.name} is not wired into the Xcode project")
        require(re.search(rf"{re.escape(source.name)} in Sources", project), f"{source.name} is not in Sources")
    require("MARKETING_VERSION = 2.5" in project, "iOS marketing version is not 2.5")
    require("test_cases_v2.0_supplement.json in Resources" in project, "iOS v2 test supplement is not bundled")


def check_cross_platform_contract() -> None:
    required_fields = {
        "contractVersion", "intent", "routeConfidence", "scenarioFrame", "recommendedExpressions",
        "learningPoints", "rehearsalUpdate", "capsuleProposal", "skillTrace", "metrics", "warnings",
        "pathContext", "debriefReport", "branchComparison", "nextTask",
        "requestExpression", "keyPhrases", "exampleSentences", "sceneContinuity",
    }
    ios_models = (IOS / "Models.swift").read_text(encoding="utf-8")
    android_models = (ROOT / "android" / "app" / "src" / "main" / "java" / "com" / "example" / "nativeenglish" / "Models.kt").read_text(encoding="utf-8")
    for field in required_fields:
        require(field in ios_models, f"iOS contract missing {field}")
        require(field in android_models, f"Android contract missing {field}")
    for label in ["场景", "胶囊", "复习", "我的"]:
        require(label in (IOS / "ContentView.swift").read_text(encoding="utf-8"), f"iOS tab missing {label}")
        require(label in (ROOT / "android" / "app" / "src" / "main" / "java" / "com" / "example" / "nativeenglish" / "MainActivity.kt").read_text(encoding="utf-8"), f"Android tab missing {label}")
    suites = []
    for name in ["test_cases_v1.0.json", "test_cases_v2.0_supplement.json"]:
        suites.extend(json.loads((ROOT / "test-data" / name).read_text(encoding="utf-8"))["cases"])
    automatic = sum(case["inputMode"] == "键盘文本" for case in suites)
    require(len(suites) == 178 and automatic == 84, "expected 178 total cases split into 84 automatic and 94 manual")


def main() -> int:
    checks = [check_json, check_skills, check_ios_project, check_cross_platform_contract]
    for check in checks:
        check()
        print(f"PASS {check.__name__}")
    print("PASS all static project checks")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as error:
        print(f"FAIL {error}", file=sys.stderr)
        raise
