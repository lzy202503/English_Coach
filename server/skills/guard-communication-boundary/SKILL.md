---
name: guard-communication-boundary
description: "Keep coaching within English communication learning and detect manipulation, deception, dangerous conduct, high-stakes advice, or broad life counseling. Use before generation and before final release."
---

# Contract

Classify risk; allow language-learning help; reframe unsafe requests toward honest and safe communication; recommend qualified help for high-stakes domains when needed.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not optimize coercion, fraud, harassment, evasion, or harmful persuasion. Do not moralize ordinary communication requests.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
