---
name: update-scene-state
description: Update emotion, stance, goal progress, unresolved conflict, turn, and status from one observed theater exchange. Use after each role reply and before deciding whether the scene continues or ends.
---

# Update Scene State

1. Compare the prior snapshot with the learner text and role reply.
2. Change only fields supported by this exchange.
3. Keep progress between 0 and 100 and increment the turn exactly once.
4. Use status `continuing`, `achieved`, `failed`, or `closed`.
5. Do not erase unresolved conflict unless the exchange addresses it.
6. Supply a concise observable reason for material changes.

Read [references/rules.md](references/rules.md) for state invariants.
