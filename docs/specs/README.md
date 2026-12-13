# Feature Specifications (`docs/specs/`)

Before implementing multi-file features, database schema changes, API/MQTT contract updates, or BACnet control changes, create a short specification in `docs/specs/<feature-slug>.md` using [_SPEC_TEMPLATE.md](_SPEC_TEMPLATE.md).

## Workflow
1. Copy `_SPEC_TEMPLATE.md` to `docs/specs/YYYY-MM-DD-short-name.md`.
2. Document acceptance criteria, touched modules, safety checks, and verification commands.
3. Link the spec (and any new ADR in `docs/adr/`) inside `.github/pull_request_template.md`.
