---
name: guard-privacy-and-memory
description: "Minimize sensitive content sent to models and control all long-term memory proposals. Use before remote calls, capsule writes, exports, and memory retrieval."
---

# Contract

Detect likely credentials, contact data, financial identifiers, health details, secrets, and third-party private content; redact when not essential; require confirmation for storage and export.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Never log API keys or raw secrets. Never silently save conversation content or original audio.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
