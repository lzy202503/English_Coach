"""FSRS adapter with an explicit deterministic fallback for offline setup."""
from __future__ import annotations

from datetime import datetime, timedelta, timezone
import json
from typing import Any


def schedule(payload: dict[str, Any]) -> dict[str, Any]:
    rating_value = int(payload.get("rating", 3))
    if rating_value not in (1, 2, 3, 4):
        raise ValueError("rating must be 1, 2, 3, or 4")
    now = datetime.now(timezone.utc)
    try:
        from fsrs import Card, Rating, Scheduler

        raw_card = payload.get("cardJson")
        card = Card.from_json(json.dumps(raw_card)) if isinstance(raw_card, dict) else Card()
        card, review_log = Scheduler(enable_fuzzing=False).review_card(card, Rating(rating_value), review_datetime=now)
        return {
            "algorithm": "FSRS", "cardJson": json.loads(card.to_json()),
            "reviewLogJson": json.loads(review_log.to_json()), "due": card.due.isoformat(),
        }
    except ImportError:
        intervals = {1: 1, 2: 2, 3: 4, 4: 7}
        reviews = int(payload.get("reviewCount", 0))
        days = intervals[rating_value] * max(1, min(16, 2 ** max(0, reviews - 1)))
        return {
            "algorithm": "fixed-interval-fallback", "cardJson": None, "reviewLogJson": None,
            "due": (now + timedelta(days=days)).isoformat(),
            "warning": "Install the fsrs package to enable FSRS scheduling.",
        }
