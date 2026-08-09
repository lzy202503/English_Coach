import json
import os
import sys
import threading
import unittest
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from unittest.mock import patch

SERVER = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SERVER))

from coach_contract import ContractError, validate_response
from review_scheduler import schedule
from skill_runtime import REGISTRY, SKILL_NAMES, coach, detect_intent, grade


class SkillRuntimeTests(unittest.TestCase):
    def test_all_skills_load(self):
        self.assertEqual(set(SKILL_NAMES), set(REGISTRY))
        self.assertEqual(22, len(REGISTRY))

    def test_theater_turn_keeps_role_state_and_branch_metadata(self) -> None:
        response = coach({
            "text": "Dad, I'm worried about your health. Would you be open to talking about it?",
            "rehearsalState": {
                "active": True, "stage": "theater", "role": "爸爸", "goal": "温和劝父亲戒烟",
                "turn": 2, "mode": "coached", "branchId": "branch-demo",
                "parentNodeId": "1d8d4c4a-d2cd-47f9-b447-855614132222",
                "sceneDefinition": {"roleName": "爸爸", "initialStance": "抗拒", "maxTurns": 8},
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertEqual("爸爸", update["role"])
        self.assertEqual("branch-demo", update["branchId"])
        self.assertEqual(3, update["sceneState"]["turn"])
        self.assertIn("coachFeedback", update)
        names = {item["name"] for item in response["skillTrace"]}
        self.assertIn("perform-consistent-role", names)
        self.assertIn("fork-conversation-path", names)
        self.assertIn("synthesize-growing-handbook", names)

    def test_capsule_recall_returns_observable_assessment(self) -> None:
        response = coach({
            "text": "Dad, I'm worried about your health. Would you consider quitting?",
            "rehearsalState": {
                "active": True, "stage": "recall", "role": "coach",
                "goal": "温和劝父亲戒烟", "turn": 0,
                "referenceExpression": "Dad, I'm worried about your health. Would you consider quitting?",
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertTrue(update["passed"])
        self.assertTrue(update["completed"])
        self.assertEqual("recall", update["stage"])
        self.assertIn("assess-learner-performance", [item["name"] for item in response["skillTrace"]])

    def test_setup_turn_does_not_award_progress(self) -> None:
        response = coach({
            "text": "开始五轮场景演练：温和劝父亲戒烟。",
            "rehearsalState": {"active": True, "stage": "rehearsal", "goal": "温和劝父亲戒烟", "turn": 0},
        }, force_mock=True)
        self.assertIsNone(response["rehearsalUpdate"]["passed"])

    def test_theater_does_not_complete_before_five_effective_turns(self) -> None:
        response = coach({
            "text": "Dad, I care about you and I want to help you quit together.",
            "rehearsalState": {
                "active": True, "stage": "theater", "role": "爸爸", "goal": "温和劝父亲戒烟",
                "turn": 3, "sceneState": {"goalProgress": 90, "turn": 3, "status": "continuing"},
                "sceneDefinition": {"roleName": "爸爸", "maxTurns": 8},
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertEqual(4, update["turn"])
        self.assertFalse(update["completed"])
        self.assertEqual("continuing", update["endingDecision"]["status"])

    def test_fifth_turn_can_complete_with_source_linked_debrief(self) -> None:
        response = coach({
            "text": "Dad, I care about you. Could we find some help together?",
            "rehearsalState": {
                "active": True, "stage": "theater", "role": "爸爸", "goal": "温和劝父亲戒烟",
                "turn": 4, "parentNodeId": "node-4", "sceneState": {"goalProgress": 60, "turn": 4, "status": "continuing"},
                "sceneDefinition": {"roleName": "爸爸", "maxTurns": 8},
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertEqual(5, update["turn"])
        self.assertTrue(update["completed"])
        self.assertEqual("achieved", update["endingDecision"]["status"])
        self.assertIsNotNone(update["debriefReport"])
        self.assertIsNotNone(update["nextTask"])
        self.assertLessEqual(len(update["debriefReport"]["whatWorked"]), 3)

    def test_eighth_turn_is_a_soft_limit_not_forced_success(self) -> None:
        response = coach({
            "text": "Dad, can we talk about it again tomorrow?",
            "rehearsalState": {
                "active": True, "stage": "theater", "role": "爸爸", "goal": "温和劝父亲戒烟",
                "turn": 7, "sceneState": {"goalProgress": 10, "turn": 7, "status": "continuing"},
                "sceneDefinition": {"roleName": "爸爸", "maxTurns": 8},
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertEqual("softLimit", update["endingDecision"]["status"])
        self.assertFalse(update["completed"])

    def test_user_can_end_early_and_get_non_fabricated_debrief(self) -> None:
        response = coach({
            "text": "SCENE_END：用户主动结束。",
            "rehearsalState": {
                "active": True, "stage": "theater", "role": "爸爸", "goal": "温和劝父亲戒烟",
                "turn": 2, "pathContext": {"recentTurns": ["Learner: I care about you.", "Role: I know."]},
            },
        }, force_mock=True)
        update = response["rehearsalUpdate"]
        self.assertTrue(update["completed"])
        self.assertEqual("userEnded", update["endingDecision"]["status"])
        self.assertIn("用户选择", update["debriefReport"]["outcomeReason"])

    def test_routes_scene_without_mode_switch(self):
        intent, confidence = detect_intent("我不知道怎么劝爸爸戒烟", [], None)
        self.assertEqual("scenario", intent)
        self.assertGreater(confidence, 0.8)

    def test_routes_mixed_language_polish(self):
        response = coach({"text": "我想跟 manager 说 deadline 太赶，但不想 sound like I’m complaining"}, force_mock=True)
        names = {item["name"] for item in response["skillTrace"]}
        self.assertIn("understand-mixed-language", names)
        self.assertIn("coach-english-pragmatics", names)

    def test_mock_contract_and_capsule(self):
        response = coach({"text": "我不知道怎么劝爸爸戒烟"}, force_mock=True)
        self.assertEqual(2, response["contractVersion"])
        self.assertTrue(response["capsuleProposal"]["requiresConfirmation"])
        self.assertTrue(grade("我不知道怎么劝爸爸戒烟", response)["passed"])
        self.assertEqual(3, len(response["recommendedExpressions"]))
        self.assertIn("quit smoking vs smoke less", [item["part"] for item in response["naturalnessPoints"]])

    def test_contract_rejects_lost_number(self):
        response = coach({"text": "告诉他我周五交付"}, force_mock=True)
        response["originalText"] = "预算是1200元"
        with self.assertRaises(ContractError):
            validate_response(response, "预算是1200元")

    def test_review_scheduler_has_due_date(self):
        result = schedule({"rating": 3, "reviewCount": 1})
        self.assertIn(result["algorithm"], {"FSRS", "fixed-interval-fallback"})
        self.assertIn("due", result)

    def test_map_and_slow_speech_continue_current_scene(self):
        request = {"text": "请说慢一点，并在地图上指一下路线"}
        request["history"] = [{"role": "user", "content": "我想问去火车站的路"}]
        response = coach(request, force_mock=True)
        self.assertEqual("progression", response["sceneContinuity"]["relation"])

    def test_refusal_hypothesis_is_current_scene_branch(self):
        request = {"text": "如果对方拒绝回答，我该怎么回复？"}
        request["history"] = [{"role": "user", "content": "我想问去火车站的路"}]
        response = coach(request, force_mock=True)
        self.assertEqual("branch", response["sceneContinuity"]["relation"])

    def test_structured_teaching_atoms_are_speakable(self):
        response = coach({"text": "我想礼貌地劝爸爸戒烟"}, force_mock=True)
        self.assertTrue(response["keyPhrases"][0]["text"])
        self.assertTrue(response["keyPhrases"][0]["chinese"])
        self.assertTrue(response["exampleSentences"][0]["english"])
        self.assertTrue(response["exampleSentences"][0]["chinese"])

    def test_real_provider_path_retries_without_response_format(self):
        source = "我明天可能会迟到"
        provider_result = coach({"text": source}, force_mock=True)
        calls = []

        class ProviderHandler(BaseHTTPRequestHandler):
            def do_POST(self):
                length = int(self.headers.get("Content-Length", "0"))
                payload = json.loads(self.rfile.read(length))
                calls.append(payload)
                if "response_format" in payload:
                    self.send_response(400)
                    self.end_headers()
                    return
                data = json.dumps({
                    "choices": [{"message": {"content": json.dumps(provider_result, ensure_ascii=False)}}],
                    "usage": {"prompt_tokens": 10, "completion_tokens": 20},
                }, ensure_ascii=False).encode("utf-8")
                self.send_response(200)
                self.send_header("Content-Type", "application/json")
                self.send_header("Content-Length", str(len(data)))
                self.end_headers()
                self.wfile.write(data)

            def log_message(self, *_):
                return

        httpd = ThreadingHTTPServer(("127.0.0.1", 0), ProviderHandler)
        thread = threading.Thread(target=httpd.serve_forever, daemon=True)
        thread.start()
        env = {
            "LLM_API_KEY": "test-key",
            "LLM_MODEL": "compatible-test-model",
            "LLM_BASE_URL": f"http://127.0.0.1:{httpd.server_port}/v1",
        }
        try:
            with patch.dict(os.environ, env, clear=False):
                result = coach({"text": source}, force_mock=False)
        finally:
            httpd.shutdown()
            httpd.server_close()
            thread.join(timeout=2)
        self.assertEqual(2, len(calls))
        self.assertIn("response_format", calls[0])
        self.assertNotIn("response_format", calls[1])
        self.assertEqual("compatible-test-model", result["metrics"]["model"])
        self.assertEqual(10, result["metrics"]["inputTokens"])


if __name__ == "__main__":
    unittest.main()
