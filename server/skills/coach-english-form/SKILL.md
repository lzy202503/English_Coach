---
name: coach-english-form
description: "Generate or improve accurate, natural, speakable English and explain the highest-value grammar, collocation, wording, or sentence-pattern changes. Use for expression and polishing turns."
---

# Contract

Produce one recommended expression and at most two useful alternatives; explain one to three transferable points in Chinese; respect learner level.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not overcorrect harmless variation. Do not claim one valid dialect is universally wrong.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
