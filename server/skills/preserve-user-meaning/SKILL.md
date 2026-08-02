---
name: preserve-user-meaning
description: "Check that proposed English preserves names, numbers, dates, negation, conditions, modality, and commitment strength. Use for every recommended expression before release."
---

# Contract

Compare source slots with each proposed expression; list preserved and mismatched slots; fail on any critical mismatch.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not improve style by changing facts. Do not turn a suggestion into a promise, order, or certainty.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
