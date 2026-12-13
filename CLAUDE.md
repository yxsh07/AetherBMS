@AGENTS.md

## Claude Code Compatibility Notes

- **Canonical Rules & Invariants**: Inherited directly from `AGENTS.md` above.
- **Scoped Subsystem Contexts**: When editing inside `backend/`, `sim-adapter/`, `mobile-android/`, or `web-2d-twin/`, also read that directory's `AGENTS.md`.
- **Portable Domain Skills**: Project skills live in `.agents/skills/<skill-name>/SKILL.md` (`prototype-bootstrap-and-demo`, `timescaledb-hvac-backend`, `boptest-adapter`, `android-cloud-bridge`, `aetherbms-e2e-testing`). Read `.agents/skills/prototype-bootstrap-and-demo/SKILL.md` first when installing dependencies, BOPTEST, or the Android emulator on a fresh clone.
