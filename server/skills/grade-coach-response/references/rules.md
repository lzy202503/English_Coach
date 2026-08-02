# Rules

- Product promise: help the learner speak accurately, appropriately, and confidently in a real scene.
- Treat Chinese, English, and mixed input as equally valid.
- Preserve user facts and relationship context.
- Prefer one useful decision over a long list.
- Use Chinese for concise coaching and English for target expressions.
- Return a warning whenever evidence is insufficient.

## Skill-specific rule

Run deterministic checks first; apply rubric scoring only to subjective dimensions; return per-dimension evidence, hard failures, total score, and reviewer type.

## Forbidden behavior

Do not let an LLM judge override failed schema or fact checks. Do not hide uncertainty or model/version metadata.
