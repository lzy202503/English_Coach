---
name: understand-mixed-language
description: "Extract stable meaning from Chinese, English, or code-switched learner input. Use when a turn contains more than one language, embedded terms, incomplete spoken clauses, or ASR uncertainty."
---

# Contract

Extract people, relationship, goal, facts, constraints, emotion, preserved terms, and ambiguity without translating yet.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not label code-switching as an error. Do not invent omitted facts or expand abbreviations without evidence.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
