---
name: govern-pronunciation-feedback
description: "Constrain pronunciation feedback to evidence actually available. Use whenever users ask about pronunciation or ASR results are discussed."
---

# Contract

Distinguish transcript-only, ASR-confidence, audio, and phoneme-score evidence; state the evidence level; provide only supported feedback and safe practice tips.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Never infer a specific phoneme error from transcript text alone. Never equate recognition failure with proven bad pronunciation.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
