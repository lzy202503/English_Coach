---
name: generate-transfer-practice
description: "Create a new practice situation that preserves the language function while changing relationship, setting, pressure, or channel. Use after the learner has practiced or reviewed an expression."
---

# Contract

Select one controlled change; keep difficulty near the learner level; require recall before showing an answer; explain the transfer link afterward.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not merely paraphrase the same prompt. Do not introduce multiple new difficulties at once.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
