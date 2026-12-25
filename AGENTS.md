# AGENTS.md

## Repository Purpose

This repository owns the `OZ - Wallet` Rising World plugin.

## Ownership

Owns:
- wallet and economy business logic
- currency registration
- player balances
- transaction history
- standalone wallet UI
- public wallet API for optional plugin integrations

Does not own:
- generic UI, settings, persistence, logging, or transport helpers
- feature-specific spending rules for GPS, land claim, Discord, admin-utils, or intercom
- reusable infrastructure that belongs in `rw-plugin-oz-tools`

## Dependencies

- Hard runtime dependency: `rw-plugin-oz-tools`
- No required v1 dependency on GPS, Discord, Land Claim, Admin Utils, or Global Intercom

## Mandatory Workflow Rules

- Preserve the Java 25 baseline.
- Keep wallet economy state local to this plugin.
- Use `rw-plugin-oz-tools` helpers for shared runtime concerns.
- Do not put the wallet overview into `PlayerPluginSettingsOverlay`.
- Treat API result objects and the four public main-class methods as the compatibility surface for sibling plugins.
- Do not expose `WalletService` or database internals as public integration API.
- Keep `README.md`, `HISTORY.md`, and `PLANS.md` aligned with behavior changes.
- Keep the `plugin.yml` entry class as the sole Rising World `Listener` and sole
  `registerEventListener(...)` target. It may only wire lifecycle, delegate
  events/settings, and expose thin compatibility facades; feature workflows,
  persistence, UI, integrations, and timers belong in thematic classes.

## Validation

- Run `mvn -B -DskipTests package` for build-impacting changes.
- Run `scripts/verify-plugin-api.sh --summary` plus targeted `--class` or `--method` checks when adding or changing Rising World API calls.
- Run `mvn -B test` when tests exist.

## CodeMap

For unfamiliar modules and cross-repository impact, start at [the local CodeMap](.codemap/README.md) and use the [CodeMap skill](.agents/skills/codemap/SKILL.md). Verify relevant source and update and validate affected entries when indexed information changes.

## Temporary resources — definition of done

- Every agent owns its scratch files, processes and delegated work. Pass these
  rules to every delegate. Use a private `mktemp -d` run under an absolute
  `RW_TEMP_ROOT` (default `${XDG_CACHE_HOME:-$HOME/.cache}/risingworld/runs`)
  outside Git or explicitly ignored. Record task, owner and state in RUN,
  assign unique subdirectories and track shared users until the last exits.
- Reuse safe persistent Maven, Yarn and npm caches. Serialize conflicting
  installs or isolate divergent artifacts, SNAPSHOTs and clean verification.
  Never routinely copy whole caches. Remove temporary stores after use.
- At last use, including failure or cancellation, stop owned services and
  remove disposable outputs. Use teardown where safe. Automate deletion only
  inside verified owned scratch areas. Never sweep TMPDIR, shared caches,
  active or foreign runs, or delete by age. Before removing clones or worktrees
  verify delivery, dirty files, local-only history and other users. Preserve
  needed work and branches. Use `git worktree remove`, never recursive deletion
  of registered trees. Review stale registrations before pruning.
- Verify delegates finished, cleanup and Git registrations before closing.
  Report cleanup even if empty. List each required recovery item or blocker
  with absolute path, task, owner, reason, approximate size and cleanup date
  or trigger. Recheck at that point. Unresolved cleanup stays open.
