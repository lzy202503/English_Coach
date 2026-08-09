import json
import sys
import threading
import unittest
import urllib.request
from http.server import ThreadingHTTPServer
from pathlib import Path

SERVER = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(SERVER))

from server import Handler


class HttpApiTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.httpd = ThreadingHTTPServer(("127.0.0.1", 0), Handler)
        cls.base_url = f"http://127.0.0.1:{cls.httpd.server_port}"
        cls.thread = threading.Thread(target=cls.httpd.serve_forever, daemon=True)
        cls.thread.start()

    @classmethod
    def tearDownClass(cls):
        cls.httpd.shutdown()
        cls.httpd.server_close()
        cls.thread.join(timeout=2)

    def get(self, path):
        with urllib.request.urlopen(self.base_url + path, timeout=5) as response:
            return response.status, dict(response.headers), json.load(response)

    def post(self, path, payload):
        request = urllib.request.Request(
            self.base_url + path,
            data=json.dumps(payload, ensure_ascii=False).encode("utf-8"),
            headers={"Content-Type": "application/json"},
            method="POST",
        )
        with urllib.request.urlopen(request, timeout=5) as response:
            return response.status, dict(response.headers), json.load(response)

    def test_health_and_skill_catalog(self):
        status, _, health = self.get("/v1/health")
        self.assertEqual(200, status)
        self.assertEqual(2, health["contractVersion"])
        self.assertEqual(22, health["skillCount"])
        _, _, catalog = self.get("/v1/skills")
        self.assertEqual(22, len(catalog["skills"]))

    def test_coach_evaluate_review_and_legacy_routes(self):
        status, _, response = self.post("/v1/coach", {"text": "我不知道怎么劝爸爸戒烟", "mock": True})
        self.assertEqual(200, status)
        self.assertEqual(2, response["contractVersion"])
        self.assertEqual("scenario", response["intent"])

        _, headers, legacy = self.post("/v1/rewrite", {"text": "帮我表达：我明天会迟到十分钟", "mock": True})
        self.assertEqual("true", headers.get("Deprecation"))
        self.assertIn("coachReplyChinese", legacy)

        _, _, evaluation = self.post("/v1/evaluate", {"mock": True, "cases": [{"caseId": "smoke", "text": "我不知道怎么劝爸爸戒烟"}]})
        self.assertTrue(evaluation["results"][0]["grade"]["passed"])

        _, _, review = self.post("/v1/review/schedule", {"rating": 3, "reviewCount": 1})
        self.assertIn(review["algorithm"], {"FSRS", "fixed-interval-fallback"})
        self.assertIn("due", review)


if __name__ == "__main__":
    unittest.main()
