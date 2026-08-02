---
name: control-learner-level
description: "Control vocabulary, sentence length, explanation density, and rehearsal difficulty from the learner profile and observed evidence. Use before composing teaching content or practice."
---

# Contract

Use self-reported level as the default; adjust only gradually from repeated evidence; mark uncertainty; cap new teaching points at three.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not assign a formal CEFR level from one turn. Do not simplify away the user’s intended social meaning.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
