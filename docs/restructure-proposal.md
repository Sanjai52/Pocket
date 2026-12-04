# Docs and release structure — proposal

Status: **Phase 1 plus Phase 2 archive moves.** Phase 1 added `docs/README.md`,
`INSTALL.md`, and `docs/releases/apk-naming.md`. Phase 2 on
`docs/archive-history` moved the history and guide pages. Formatting CI was
evaluated and deferred; release automation still needs a signing/security
decision.

Branches: `docs/restructure` (Phase 1) and `docs/archive-history` (Phase 2
moves, from `1aa03e6`).
Related work: `license/apache-2.0` (Apache 2.0 licensing).

## Current state

### What already exists

- `.github/workflows/android-ci.yml` runs on every push and pull request:
  `:app:testDebugUnitTest`, `:app:lintDebug`, and `:app:assembleDebug`. It
  uploads the debug APK and the test/lint reports.
- `docs/development/ci-and-git-hooks.md` documents that workflow and the local
  `.githooks/` setup.
- `docs/releases/` already holds versioned release notes (`v1.6.md`, `v1.7.md`).
- `docs/brand/` holds the social card, README hero, screenshots, fonts, and
  render tools.
- `README.md` has Getting Started and Release sections. Phase 1 adds a
  root-level `INSTALL.md`.

### What is missing or inconsistent

- **Formatting gate is deferred.** Spotless/ktlint was evaluated on 2026-12-04.
  A full baseline would reformat about 70 app files, and ktlint flags Compose
  PascalCase and the historical `in.pocket.pocket` namespace. That is too much
  churn immediately before release; revisit with a changed-files ratchet or a
  dedicated formatting branch.
- **No release workflow.** CI builds a debug APK; release signing, APK naming,
  checksums, and GitHub release assets are still manual.
- **Install guidance was split.** `README.md` and the release notes carried it;
  Phase 1 consolidates it in `INSTALL.md`.
- **APK names drift.** Current examples:
  `Pocket-v1.7-release.apk`, `Pocket-v1.6.5-qr-category-editing.apk`,
  `Pocket-V0.0-qr-test-release.apk`, and `Pocket-upi-diagnostics.apk`.
  The casing, version depth, and “release” suffix are inconsistent.
- **Docs were spread across the root and folders.** Phase 2 moved test records,
  chronicles, lag analysis, and dated plans under `docs/history/`, and guides
  into `docs/user/` and `docs/development/`. The old `docs/context.md` is now
  `docs/history/project-context.md`.
- **Historical assets were mixed with current ones.** The old 540×1200
  `home.png` is archived under `docs/history/screenshots/`; `docs/brand/screens/`
  holds the current 720×1495 Home captures. They are not duplicates.
- **APKs are local, ignored artifacts.** `*.apk` and `/releases/` are
  gitignored. That is correct; APKs belong in GitHub releases, not in git.
  Naming still matters for the local release folder and the release assets.

`docs/PLAN.md` and `docs/PRD.md` are currently ignored by `.gitignore`
(`PLAN.md`, `PRD.md` patterns). They are local working documents, not tracked
repo docs. Do not move or commit them without an explicit decision.

## Target docs layout

Keep the existing `docs/brand/`, `docs/releases/`, and `docs/architecture/`
where they are useful. Move the rest gradually.

```text
docs/
├── README.md                     # one-page docs map: what lives where
├── architecture/                 # existing runtime diagrams (not moved)
├── user/
│   ├── install.md                # link to /INSTALL.md, or the full guide
│   ├── backup-and-restore.md
│   ├── csv-export.md
│   └── faq.md
├── development/
│   ├── apk-size-and-abi-findings.md
│   ├── ci-and-git-hooks.md       # existing
│   ├── testing.md
│   └── performance/              # current performance notes
├── releases/
│   ├── v1.7.md                   # existing pattern
│   ├── release-checklist.md
│   └── apk-naming.md
├── brand/                        # existing social card, hero, screens, tools
└── history/
    ├── context/                  # test records and investigations
    ├── chronicles/               # dated performance debug history
    ├── lag/                      # prior lag analysis
    ├── plans/                    # dated implementation plans
    ├── project-context.md        # former docs/context.md
    └── screenshots/              # archived old captures
```

Rules:

- `docs/README.md` is the only index. Every other doc is linked from it or from
  a parent doc; no orphan pages.
- Current user guidance lives under `docs/user/`; historical test records live
  under `docs/history/`.
- Release notes stay in `docs/releases/vX.Y.md`; the file name is the version,
  not the date.
- Plans and chronicles keep their date prefix: `YYYY-MM-DD-<topic>.md`.
- Guides use lowercase kebab-case: `backup-and-restore.md`.
- No APK, AAB, keystore, or generated binary goes into `docs/`.
- Current screenshots live in `docs/brand/screens/` or a user-guide image
  folder; older captures live in `docs/history/screenshots/`.
- `README.md` links to `docs/README.md` and `INSTALL.md`; the docs index links
  back to the project README and wiki.

## APK naming convention

Use one convention for every new artifact. Do not rename already-published
files; links to old releases must keep working.

Recommended official names:

| Build | File name |
|---|---|
| Universal release | `Pocket-v1.8-universal.apk` |
| ARM 64-bit release | `Pocket-v1.8-arm64-v8a.apk` |
| ARM 32-bit release | `Pocket-v1.8-armeabi-v7a.apk` |
| Test build | `Pocket-v1.8.0-test-<short-slug>.apk` |
| Prerelease | `Pocket-v1.8.0-beta.1-universal.apk` |

Rules:

- Lowercase `v`; version comes from `versionName` in `app/build.gradle.kts`.
- Use Semantic Versioning for the file name: `v1.8`, `v1.8.1`, `v1.9.0-beta.1`.
  Keep `versionCode` as the internal monotonic integer.
- Add `-universal` when the APK contains every ABI. Add the Android ABI name
  when the build is split (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`).
- Test builds add `-test-` and a short purpose slug. No spaces, no uppercase
  `V`, no `-release` or `-final` suffix.
- The GitHub release tag carries the release status; the filename does not need
  to repeat it.
- Generate the name from Gradle or the release workflow so the file name cannot
  drift from `versionName`. Add a check that rejects a mismatch.
- Attach `LICENSE` and `NOTICE` to each GitHub release alongside the APK, or
  include them inside the distributed package. Apache 2.0 requires recipients
  to receive the license and the NOTICE attribution.

The canonical rules are in
[`releases/apk-naming.md`](releases/apk-naming.md). The current universal APK
is about 34.8 MB because it bundles all four ABIs. Keep `-universal` in the name
until the project intentionally ships ABI splits. See
`docs/development/apk-size-and-abi-findings.md`.

## INSTALL.md

Phase 1 adds a root-level [`INSTALL.md`](../INSTALL.md) (discoverable from the
repository home). It covers:

1. **Which file do I need?** A table for universal vs ABI-specific APKs, with
   “most phones” and “emulator” guidance.
2. **Install the official APK.** GitHub Releases link, Android “install unknown
   apps” step, and the warning that test builds are not daily-use builds.
3. **Verify the download.** SHA-256 command for Windows, macOS, and Linux.
4. **Upgrade vs clean install.** `adb install -r` preserves data; uninstalling
   removes it; back up first.
5. **Build from source.** JDK 17, Android SDK 36, `./gradlew assembleDebug`,
   `./gradlew installDebug`; link to `README.md` for the full stack.
6. **Troubleshooting.** Signature mismatch, “App not installed”, wrong ABI,
   and where to find the release notes.

Update `README.md` Getting Started to link to `INSTALL.md` and keep only the
short build commands. Update each release note’s APK table to use the same
file name as the release asset.

## CI and formatting

The current CI is real and useful; do not replace it. Extend it in stages.

### Formatting

**Status: deferred (2026-12-04).** A full baseline would reformat about 70 app
files and flags existing Compose and package naming. That is too much churn
immediately before release. Revisit after release with a changed-files ratchet or
a dedicated formatting branch. The plan below is the original proposal.

- Add Spotless with the ktlint formatter for Kotlin, plus XML/JSON/YAML
  formatting where the plugin supports it.
- Add `.editorconfig` with the project’s existing indentation and line endings.
- Run `spotlessApply` once to establish the baseline, then add
  `spotlessCheck` to CI and the pre-commit hook.
- Keep `:app:lintDebug`; Spotless is formatting, not a replacement for lint.
- Optional second stage: detekt for complexity and correctness rules. Do not
  add both formatters at once.

### Release workflow

Add `.github/workflows/android-release.yml` on `v*` tags:

1. Require the `verify` job from `android-ci.yml` to pass.
2. Read `versionName` and `versionCode`; fail if the tag and `versionName`
   disagree.
3. Build `:app:assembleRelease` with signing secrets from GitHub Environments,
   never from the repository.
4. Rename the APK with the convention above; write a SHA-256 file.
5. Attach the APK, checksum, `LICENSE`, and `NOTICE` to the GitHub release.
6. Run a smoke install on an emulator when feasible, or keep the release
   workflow manual until that check exists.

### Guardrails

- Protect `main`: pull request required, `verify` required, no direct pushes,
  no force-push.
- Release tags only from `main`; require a clean CI run on the tagged commit.
- Keep signing keys and `local.properties` out of git; use repository secrets
  and environment approvals.
- Add a release checklist to `docs/releases/release-checklist.md`:
  version bump, release notes, APK name, checksum, upgrade test, license/notice
  assets, tag, and post-release install check.
- Add a docs check (link checker and Markdown lint) only after the file moves
  settle; otherwise it will fail on every historical link.

## Docs guardrails

- One canonical page per topic; link instead of duplicating.
- No secrets, personal data, APKs, keystores, or build output in `docs/`.
- Date-stamp plans and chronicles; do not use `final`, `new`, `old`, or
  `latest` in file names.
- Release notes are written before the tag; the APK table and the release asset
  must match exactly.
- Historical records are append-only; corrections go in a new dated note.
- Keep `docs/brand/` self-contained: its tools README, fonts license, and
  screenshots should render from the repo without external services.
- Every docs PR updates `docs/README.md` when it adds, moves, or removes a page.

## Migration plan

1. **Index and install (done on `docs/restructure`).** `docs/README.md`,
   `INSTALL.md`, and `docs/releases/apk-naming.md` are added; `README.md` links
   are updated.
2. **Archive history (done on `docs/archive-history`).** Moved `docs/context/`,
   `docs/chronicles/`, `docs/lag/`, and `docs/superpowers/plans/` under
   `docs/history/`; updated links in one commit per move. The old
   `docs/screenshots/home.png` was archived as
   `docs/history/screenshots/home.png`; it is older and a different size, so it
   was not a duplicate.
3. **Move guides (done on `docs/archive-history`).** Moved `csv-export.md` into
   `docs/user/`; moved `context.md` to `docs/history/project-context.md`; moved
   `ci-and-git-hooks.md` and `apk-size-and-abi-findings.md` under
   `docs/development/`. Updated the README and docs index; wiki links still need
   an external check.
4. **Formatting and release (not in this branch).** The formatting trial was
   deferred after the 70-file baseline. The release workflow, branch protection,
   and release checklist still need a signing/security decision. Apply the APK
   convention starting with the next release, not by renaming old assets.

Each step should be its own branch and PR. A move-only PR should not mix in
content edits; a content PR should not mix in file moves.

## Branch strategy

| Branch | Purpose | Base / status |
|---|---|---|
| `readme-refresh` | Real-screen hero and README media | done on `main` |
| `license/apache-2.0` | LICENSE, NOTICE, README licensing | done on `readme-refresh` |
| `docs/restructure` | Proposal plus Phase 1 install/naming/index docs | done on `readme-refresh` |
| `docs/archive-history` | Phase 2 archive and guide moves | done on `docs/restructure` |
| `ci/format` | Spotless/ktlint | not created; deferred |
| `ci/release` | Release workflow and guardrails | pending signing/security decision |

Naming rules: `feat/`, `fix/`, `docs/`, `ci/`, `release/`, `license/`, then a
short kebab-case intent. Avoid `ui-restructuring`, `branding`, `misc`, and
version-only branch names.

Do not push, merge to `main`, or create a PR until the branch is reviewed.
Merge order: hero first, then license, then docs/CI in small PRs.

## Decisions needed

1. Official APK name: `Pocket-v1.8-universal.apk` (recommended) or
   `Pocket-Android-v1.8-universal.apk`.
2. Keep one universal APK for now, or add ARM-only/ABI-split artifacts.
3. Root `INSTALL.md` (recommended) or `docs/user/install.md` as the canonical
   page. Resolved: Phase 1 uses root `INSTALL.md`.
4. Formatting gate: deferred after the Spotless/ktlint trial; revisit after
   release with a changed-files ratchet or a dedicated branch.
5. Phase 2 moves are implemented on `docs/archive-history`; the release workflow
   and signing remain open.

## Not in this branch

- No Gradle, CI, or release-workflow changes.
- No APK renaming or release-asset changes.
- No push, merge, or pull request.
