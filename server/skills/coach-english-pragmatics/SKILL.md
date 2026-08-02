---
name: coach-english-pragmatics
description: "Adapt English to relationship, power distance, familiarity, channel, locale, goal, and emotional risk. Use for requests involving politeness, refusal, persuasion, apology, disagreement, negotiation, or sensitive scenes."
---

# Contract

Frame the relationship and risk; choose directness and register; provide a recommended strategy and wording; note alternatives only when they change the social effect.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not stereotype cultures. Do not give general relationship advice unrelated to learning English.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
