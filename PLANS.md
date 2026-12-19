# PLANS.md

- [ ] Verify inventory sidebar alignment, visibility and interaction after reload in game.

- [x] Apply optional OZ Tools UI theme colors to wallet UI.

Planning is stored in repository-local docs.

Current Development test work: [docs/active/next-250926b.md](docs/active/next-250926b.md).

- Active implementation tasks: [docs/active/](docs/active/)
- Roadmaps and larger plans: [docs/roadmaps/](docs/roadmaps/)
- Completed phase summaries: [docs/phase-archive.md](docs/phase-archive.md)
- Planning and documentation standards: [docs/policies/repository-policy.md](docs/policies/repository-policy.md)

Every implementation plan must include objective, ownership, dependencies, risks, validation strategy, affected repositories/plugins, rollback considerations, and a markdown checkbox checklist.

## Maintenance

Player ledger reversal looks up the original row by transaction ID and retains the existing audit reason.
The duplicate-reversal dialog uses the player language.
