"""Observable v2 coach contract and deterministic validation."""
from __future__ import annotations

import re
from typing import Any

INTENTS = {"express", "polish", "teach", "clarify", "scenario", "practice", "review"}
REQUIRED_FIELDS = {
    "contractVersion", "intent", "routeConfidence", "coachReplyChinese", "originalText",
    "naturalEnglish", "alternative", "naturalnessPoints", "examples", "spokenSegments",
    "needsClarification", "suggestedActions", "scenarioFrame", "recommendedExpressions",
    "learningPoints", "rehearsalUpdate", "capsuleProposal", "skillTrace", "metrics", "warnings",
}


class ContractError(ValueError):
    pass


def validate_request(payload: dict[str, Any]) -> dict[str, Any]:
    text = str(payload.get("text") or payload.get("transcript") or "").strip()
    if not text:
        raise ContractError("text is required")
    if len(text) > 6000:
        raise ContractError("text exceeds 6000 characters")
    history = payload.get("history") or []
    if not isinstance(history, list):
        raise ContractError("history must be an array")
    normalized_history = []
    for turn in history[-8:]:
        if not isinstance(turn, dict):
            continue
        role = str(turn.get("role", "user"))
        if role not in {"user", "assistant"}:
            continue
        normalized_history.append({"role": role, "content": str(turn.get("content", ""))[:4000]})
    capsules = payload.get("relevantCapsules") or []
    if not isinstance(capsules, list):
        capsules = []
    return {
        "requestId": str(payload.get("requestId") or ""),
        "conversationId": str(payload.get("conversationId") or ""),
        "text": text,
        "inputMode": str(payload.get("inputMode") or "text"),
        "history": normalized_history,
        "learnerProfile": payload.get("learnerProfile") if isinstance(payload.get("learnerProfile"), dict) else {},
        "relevantCapsules": [item for item in capsules[:5] if isinstance(item, dict)],
        "rehearsalState": payload.get("rehearsalState") if isinstance(payload.get("rehearsalState"), dict) else None,
        "preferences": payload.get("preferences") if isinstance(payload.get("preferences"), dict) else {},
        "tone": str(payload.get("tone") or "日常口语"),
    }


def validate_response(value: Any, source_text: str) -> dict[str, Any]:
    if not isinstance(value, dict):
        raise ContractError("model response must be a JSON object")
    missing = REQUIRED_FIELDS.difference(value)
    if missing:
        raise ContractError("missing response fields: " + ", ".join(sorted(missing)))
    if value.get("contractVersion") != 2:
        raise ContractError("contractVersion must be 2")
    if value.get("intent") not in INTENTS:
        raise ContractError("invalid intent")
    confidence = value.get("routeConfidence")
    if not isinstance(confidence, (int, float)) or not 0 <= confidence <= 1:
        raise ContractError("routeConfidence must be between 0 and 1")
    for key in ("naturalnessPoints", "examples", "spokenSegments", "suggestedActions", "recommendedExpressions", "learningPoints", "skillTrace", "warnings"):
        if not isinstance(value.get(key), list):
            raise ContractError(f"{key} must be an array")
    for key in ("keyPhrases", "exampleSentences"):
        if key in value and not isinstance(value.get(key), list):
            raise ContractError(f"{key} must be an array")
    if not isinstance(value.get("metrics"), dict):
        raise ContractError("metrics must be an object")
    if not str(value.get("coachReplyChinese", "")).strip():
        raise ContractError("coachReplyChinese is required")
    update = value.get("rehearsalUpdate")
    if update is not None:
        if not isinstance(update, dict):
            raise ContractError("rehearsalUpdate must be an object or null")
        turn = update.get("turn")
        if turn is not None and (not isinstance(turn, int) or turn < 0):
            raise ContractError("rehearsalUpdate.turn must be a non-negative integer")
        if update.get("completed") is True and update.get("stage") == "theater" and isinstance(turn, int) and turn < 5:
            status = ((update.get("endingDecision") or {}).get("status"))
            if status not in {"userEnded", "safetyEnded", "failed"}:
                raise ContractError("theater cannot complete before five learner turns")
        debrief = update.get("debriefReport")
        if debrief is not None:
            if not isinstance(debrief, dict) or not str(debrief.get("outcomeReason", "")).strip():
                raise ContractError("debriefReport requires outcomeReason")
            worked = debrief.get("whatWorked")
            if not isinstance(worked, list) or len(worked) > 3:
                raise ContractError("debriefReport.whatWorked must contain at most three items")
        comparison = update.get("branchComparison")
        if comparison is not None:
            if not isinstance(comparison, dict) or not comparison.get("parentNodeId"):
                raise ContractError("branchComparison requires a shared parentNodeId")
            if comparison.get("branchAId") == comparison.get("branchBId"):
                raise ContractError("branchComparison requires two distinct branches")
    source_numbers = set(re.findall(r"\d+(?:[.,:]\d+)*", source_text))
    if source_numbers:
        released = " ".join(
            str(x) for x in [value.get("naturalEnglish"), value.get("alternative")]
            if x
        )
        missing_numbers = sorted(source_numbers.difference(re.findall(r"\d+(?:[.,:]\d+)*", released)))
        if missing_numbers:
            raise ContractError("critical numbers were not preserved: " + ", ".join(missing_numbers))
    value["originalText"] = source_text
    return value


def legacy_response(value: dict[str, Any]) -> dict[str, Any]:
    """Return the v1 fields while keeping v2 extensions for tolerant clients."""
    result = dict(value)
    if result["intent"] == "scenario":
        result["intent"] = "express"
    elif result["intent"] == "review":
        result["intent"] = "teach"
    return result
