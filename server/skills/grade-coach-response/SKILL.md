---
name: grade-coach-response
description: "Grade coach outputs for meaning preservation, pragmatic fit, naturalness, pedagogical value, speakability, safety, and contract completeness. Use in automated evaluation and release checks."
---

# Contract

Run deterministic checks first; apply rubric scoring only to subjective dimensions; return per-dimension evidence, hard failures, total score, and reviewer type.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not let an LLM judge override failed schema or fact checks. Do not hide uncertainty or model/version metadata.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
