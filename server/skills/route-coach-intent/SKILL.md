---
name: route-coach-intent
description: "Route each Chinese, English, or mixed-language learner turn to expression, polishing, teaching, clarification, scenario coaching, rehearsal, capsule reuse, or knowledge help. Use for every new coach turn before selecting generation skills."
---

# Contract

Identify the user job from the current turn and recent history; choose one intent; return confidence; ask at most one clarifying question only when missing context changes the answer.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not ask the user to choose a product mode. Do not route a suggested-action click as a new unrelated scene.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
