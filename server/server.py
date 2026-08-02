"""Zero-framework Skill API for the iOS and Android clients. Python 3.10+."""
from __future__ import annotations

import json
import os
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any

from coach_contract import ContractError, legacy_response
from review_scheduler import schedule
from skill_runtime import REGISTRY, coach, grade

PORT = int(os.getenv("PORT", "8787"))
MAX_BODY_BYTES = 256 * 1024


class Handler(BaseHTTPRequestHandler):
    def _headers(self, status: int, length: int, deprecated: bool = False) -> None:
        self.send_response(status)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(length))
        self.send_header("Access-Control-Allow-Origin", os.getenv("CORS_ALLOW_ORIGIN", "*"))
        self.send_header("Access-Control-Allow-Headers", "Content-Type, Authorization")
        self.send_header("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        if deprecated:
            self.send_header("Deprecation", "true")
        self.end_headers()

    def _send(self, status: int, value: Any, deprecated: bool = False) -> None:
        data = json.dumps(value, ensure_ascii=False).encode("utf-8")
        self._headers(status, len(data), deprecated)
        self.wfile.write(data)

    def _payload(self) -> dict[str, Any]:
        length = int(self.headers.get("Content-Length", "0"))
        if length <= 0 or length > MAX_BODY_BYTES:
            raise ContractError("invalid request body size")
        parsed = json.loads(self.rfile.read(length))
        if not isinstance(parsed, dict):
            raise ContractError("request must be a JSON object")
        return parsed

    def do_OPTIONS(self) -> None:
        self._headers(204, 0)

    def do_GET(self) -> None:
        if self.path == "/v1/health":
            self._send(200, {"status": "ok", "contractVersion": 2, "providerConfigured": bool(os.getenv("LLM_API_KEY")), "skillCount": len(REGISTRY)})
        elif self.path == "/v1/skills":
            self._send(200, {"skills": [{"name": item["name"], "version": item["version"], "enabled": True} for item in REGISTRY.values()]})
        else:
            self._send(404, {"error": "not found"})

    def do_POST(self) -> None:
        try:
            payload = self._payload()
            if self.path in {"/v1/coach", "/v1/connection-test"}:
                self._send(200, coach(payload))
            elif self.path == "/v1/rewrite":
                self._send(200, legacy_response(coach(payload)), deprecated=True)
            elif self.path == "/v1/evaluate":
                cases = payload.get("cases") or []
                results = []
                for case in cases[:200]:
                    source = str(case.get("text") or case.get("input") or "")
                    response = coach({"text": source, "history": case.get("history") or []}, force_mock=payload.get("mock"))
                    results.append({"caseId": case.get("caseId"), "response": response, "grade": grade(source, response)})
                self._send(200, {"results": results})
            elif self.path == "/v1/review/schedule":
                self._send(200, schedule(payload))
            else:
                self._send(404, {"error": "not found"})
        except (ContractError, ValueError, json.JSONDecodeError) as error:
            self._send(422, {"error": str(error), "type": type(error).__name__})
        except Exception as error:
            self._send(502, {"error": str(error), "type": type(error).__name__})

    def log_message(self, fmt: str, *args: Any) -> None:
        # Deliberately log method/status only; never request content or credentials.
        print(fmt % args)


if __name__ == "__main__":
    print(f"Skill API listening on http://0.0.0.0:{PORT}")
    print(f"Loaded {len(REGISTRY)} validated skills; provider configured={bool(os.getenv('LLM_API_KEY'))}")
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
