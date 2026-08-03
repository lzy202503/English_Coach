---
name: fork-conversation-path
description: Restore an immutable scene checkpoint and create a new child branch from a historical node. Use when the learner chooses to answer a previous role turn differently or starts an AI-generated variation from that point.
---

# Fork Conversation Path

1. Validate that the parent node belongs to the capsule.
2. Reconstruct context from the root-to-parent path only.
3. Restore the parent's scene-state snapshot.
4. Create a new branch identifier and child node; never mutate the old route.
5. Exclude sibling and future messages from model context.
6. Return enough provenance to compare the new route with its source route.

Read [references/rules.md](references/rules.md) for integrity constraints.
