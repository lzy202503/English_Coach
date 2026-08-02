---
name: coach-english-pragmatics
description: "Adapt English to relationship, power distance, familiarity, channel, locale, goal, and emotional risk. Use for requests involving politeness, refusal, persuasion, apology, disagreement, negotiation, or sensitive scenes."
---

# Contract

Frame the relationship and risk; choose directness and register; provide a recommended wording first. For a sensitive scene, include up to two contrastive alternatives only when their social effect is meaningfully different. Every alternative must name its register and explain the language-level cause of the difference, such as `please stop`, `would you consider`, `be open to`, a hedge, or a concern-first clause.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not stereotype cultures. Do not let general relationship advice dominate the English expressions and their word-, phrase-, or structure-level explanation.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
