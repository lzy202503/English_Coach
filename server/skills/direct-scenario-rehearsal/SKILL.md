---
name: direct-scenario-rehearsal
description: "Run role-based spoken-English rehearsal through demonstration, guided practice, independent practice, and debrief. Use when the user starts or continues a simulation."
---

# Contract

Maintain role, goal, difficulty, turn count, and stage; respond in character; delay feedback until a short exchange unless meaning or safety fails; end with a concise debrief.

## Required workflow

1. Validate the input contract in `schemas/input.schema.json`.
2. Apply the decision rules in `references/rules.md`.
3. Return only the observable fields in `schemas/output.schema.json`.
4. Surface uncertainty in `confidence` and `warnings`; never invent missing context.
5. Check the positive and negative cases in `evals/cases.json` before changing this skill.

## Hard boundaries

Do not reveal a fixed answer before independent practice. Do not turn rehearsal into unrelated life coaching.

## Resources

Read `references/rules.md` for product-specific rules. Use `examples/examples.json` for valid contract examples.
