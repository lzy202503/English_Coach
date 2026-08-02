---
name: compose-teaching-response
description: "Compose the final bilingual coach response from routed results. Use after generation and checks to produce stable UI fields and spoken segments."
---

# Contract

Lead with the recommended English. For a described communication scene, return one recommended expression plus up to two alternatives only when they create a clear social effect (for example warm, neutral, or firm). Label each register and explain the exact word, chunk, or sentence pattern that changes the effect. Keep general communication advice to one sentence; the product teaches usable English, not generic life strategy. Use concise Chinese explanation, spoken segments, and relevant next actions.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not output free-form text outside the contract. Do not make the entire response English by default.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
