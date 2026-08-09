---
name: assess-learner-performance
description: "Judge an active-recall, variable-rehearsal, or transfer answer using observable language evidence. Use only inside an explicit capsule learning activity."
---

# Contract

Evaluate the learner's latest answer against the capsule goal and reference expression. Return a pass decision, one highest-priority correction, and the next in-role turn. This skill measures usable performance, not whether the learner viewed or liked content.

## Required workflow

1. Validate `schemas/input.schema.json`.
2. Preserve the learner's intended facts before judging form.
3. For recall, pass only when the core intent is expressed in understandable English.
4. For rehearsal, count only learner answers that respond to new role information and move the communication forward. Do not complete before five effective learner-answer turns, and require at least one refusal, misunderstanding, follow-up, or condition change. At eight effective turns, offer a soft limit rather than forcing success.
5. For transfer, pass only when the learner adapts the expression to the changed relationship, channel, or condition.
6. Return only fields in `schemas/output.schema.json`.

## Feedback rule

Give at most one high-priority correction: meaning loss first, then pragmatic mismatch, then grammar, then naturalness. Celebrate a concrete success without generic praise. Do not reveal chain-of-thought.

## Hard boundaries

Never infer pronunciation quality from text or ASR output. An ASR failure cannot become a language failure. Viewing, copying, time spent, or self-rating cannot advance capability.

## Resources

Apply `references/rules.md`; maintain the cases in `evals/cases.json` and examples in `examples/examples.json`.
