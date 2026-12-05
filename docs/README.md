# Pocket docs

This is the map for Pocket's documentation. Start with the
[project README](../README.md) for the feature overview and
[INSTALL.md](../INSTALL.md) for download and upgrade steps.

## Start here

- [Install Pocket](../INSTALL.md) — which APK, checksum, upgrade, troubleshooting
- [Update Pocket in the app](user/auto-update.md) — in-app check, Wi-Fi
  download, and install confirmation
- [Latest release notes](releases/v1.8.md) — v1.8 changes and APK details
- [Project wiki](https://github.com/Sanjai52/Pocket/wiki) — user guide and
  long-form notes

## Releases

- [v1.8](releases/v1.8.md)
- [v1.7](releases/v1.7.md)
- [v1.6](releases/v1.6.md)
- [APK naming](releases/apk-naming.md)
- [Publishing a signed update feed](releases/update-feed.md)
- [Auto-update rollout runbook](releases/auto-update-rollout.md) — four release
  blockers and owner actions
- [APK size and ABI findings](development/apk-size-and-abi-findings.md)

## Development

- [Runtime architecture](architecture/pocket-runtime.architecture.html)
- [Auto-update reference](development/auto-update.md)
- [Auto-update design](development/auto-update-design.md)
- [Auto-update research](development/auto-update-research.md) — 12-hour checks,
  signing versus polling, industry comparison, Voxa lineage, and v1.8 audit
- [CI and Git hooks](development/ci-and-git-hooks.md)
- [Brand render tools](brand/tools/README.md)
- [Brand screens](brand/screens/) — real Home and Insights captures
- [Social preview](brand/social-preview.png) and
  [README hero](brand/hero.gif)

## User guides

- [Update Pocket in the app](user/auto-update.md)
- [CSV export](user/csv-export.md)
- [Backup and restore](../README.md#features) — currently covered in the README
- [Wiki](https://github.com/Sanjai52/Pocket/wiki)

## History and working notes

- [Project context](history/project-context.md)
- [QR and category test records](history/context/)
- [Performance chronicles](history/chronicles/)
- [Lag analysis](history/lag/)
- [Dated implementation plans](history/plans/)

## Planning

- [Docs and release structure proposal](restructure-proposal.md)

## Where new docs go

| Topic | Location |
|---|---|
| Install, backup, CSV, FAQ | `docs/user/` |
| Architecture | `docs/architecture/` |
| CI, testing, performance | `docs/development/` |
| Release notes and APK naming | `docs/releases/` |
| Brand assets and render tools | `docs/brand/` |
| Dated plans, test records, debug history | `docs/history/` |

## Docs rules

- Keep one canonical page per topic and link to it instead of copying it.
- Use lowercase kebab-case for guide names; date plans and chronicles as
  `YYYY-MM-DD-<topic>.md`; name release notes `vX.Y.md`.
- Do not commit APKs, AABs, keystores, build output, secrets, or personal data.
- Put current screenshots in `docs/brand/screens/`; older screenshots are
  archived under `docs/history/screenshots/`. Do not add a second current copy.
- Update this index when a page is added, moved, or removed.
- Keep historical records append-only; add a dated correction instead of
  rewriting the record.

The full proposal for the target layout is in
[restructure-proposal.md](restructure-proposal.md). Phase 1 added the index,
install guide, and APK naming convention; Phase 2 moved the historical and guide
pages. Formatting CI and release automation remain separate work.
