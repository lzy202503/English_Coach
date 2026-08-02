---
name: curate-scenario-capsule
description: "Propose a structured scenario capsule after a meaningful scene, rehearsal, or explicit save request. Use to create, merge, or grow the learner’s local communication manual."
---

# Contract

Summarize scene, relationship, goal, expressions, learning points, strategy, source evidence, tags, and next practice; return a proposal requiring confirmation.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not write memory directly. Do not overwrite an existing capsule or retain unnecessary sensitive details.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
