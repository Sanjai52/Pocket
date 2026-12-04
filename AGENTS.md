# Pocket — Agent Working Rules

Mandatory for every code change, no exceptions. Production ships tomorrow;
nothing broken may land.

## Verify-every-change pipeline

Run this full pipeline after ANY app-code change, before reporting done:

1. Build: `./gradlew assembleDebug` from repo root — must end `BUILD SUCCESSFUL`.
2. Uninstall device copy: `adb -s emulator-5554 uninstall in.marxen.pocket`.
3. Install + launch: `./gradlew installDebug`, then
   `adb -s emulator-5554 shell am start -n in.marxen.pocket/.MainActivity`.
4. Drive every touched screen with scripted taps
   (`adb -s emulator-5554 shell input tap X Y` / `input text` /
   `input keyevent 4` for back), locating targets via fresh
   `uiautomator dump` + bounds parsing each time — never reuse stale coordinates.
5. Assert state from dump text/bounds after each action (screen reached, values
   correct, no crash/blank). Fresh installs start at Welcome — pass it with
   Skip (540,1790) and re-seed test data when the change needs it.
6. Rendering check on touched screens: `dumpsys gfxinfo in.marxen.pocket reset`,
   interact, confirm `Total frames rendered` freezes within a few frames and
   `Slow UI thread` stays 0. Unfrozen counters = investigate before finishing.

## Environment notes

- Emulator: Pixel_6 AVD, usually `emulator-5554`. If absent, start it and wait
  for `getprop sys.boot_completed` = 1. Boot: `nohup emulator -avd Pixel_6`.
- On Git Bash, prefix adb file commands with `MSYS_NO_PATHCONV=1` and quote
  Windows paths, or remote/local paths get mangled.
- Bottom tabs (1080x2400): Home (135,2278), Calendar (405,2278),
  Insights (675,2278), Settings (945,2278). Re-dump if layout shifts.

## Commit hygiene

- Commit one file per commit. Stage one path, commit it, then move to the next
  path. Do not bundle multiple files into a single commit, even when they belong
  to the same change.
- Keep the commit message specific to that file. When a generated artifact
  depends on a source file, give the source and the artifact their own commits.
- Never use `git add .` or `git add -A`; add explicit paths so unrelated work
  cannot slip into a commit.

## Branch workflow

- Never edit `main` directly. Create a branch before the first file change.
- Use `<type>/<slug>` names: `feat/`, `fix/`, `docs/`, `ci/`, `chore/`, or
  `research/`. The slug is lowercase kebab-case, short, and specific. No spaces,
  underscores, dates, or issue numbers unless the user asks for them.
- Before creating a branch, ask: **"Which branch name should I use?"** Offer one
  recommended name and one alternative. If the user says to choose, use the
  recommended name and state it before proceeding.
- Branch from an up-to-date `main` for normal work. Fetch first and confirm the
  working tree is clean. Do not branch from a stale local `main`.
- One branch per logical change. Do not reuse a merged branch or mix unrelated
  work into a feature branch.
- A child branch is named `research/<parent-topic>-<topic>` and is created from
  its parent branch, not from `main`. Record the parent in the branch/PR
  description. A child branch must not be merged to `main` independently.
- Prefer an isolated worktree for parallel branches so the `main` checkout stays
  untouched.

## PR and merge workflow

- Never push, open a PR, merge, tag, or release unless the user explicitly asks.
- Every normal branch gets one PR targeting `main`. A child branch PR targets its
  parent branch, not `main`; the parent PR remains the only path to `main`.
- PR titles use Conventional Commits: `type(scope): imperative subject`.
- Every PR body must contain:
  - `## Summary` — the smallest useful tree, flow, or pseudocode.
  - `## Evidence` — before/after proof, commands, dumps, CI, or link-check output.
  - `## Merge Danger` — **Door:** one-way or two-way, and **Blast Radius:**.
- Before opening a PR: fetch `origin`, review the diff, resolve conflicts, and
  confirm the branch contains only the intended files.
- Wait for every required CI check to pass. Do not merge a red PR or bypass a
  required check.
- Merge with a merge commit (`gh pr merge --merge`), never squash or rebase, so
  the one-file commit history survives. Pin the reviewed head SHA with
  `--match-head-commit`.
- To integrate a child research branch, merge its PR into the parent first, then
  merge the parent PR into `main`. Never merge a child directly to `main`.
- After merging: fetch `origin/main`, verify the expected files and checks, and
  fast-forward the local `main`. Do not delete branches unless asked.

## Versioning and releases

- Never bump `versionCode` or `versionName` without explicit permission.
- When permission is given, bump both together in `app/build.gradle.kts`, update
  the release notes and APK naming references, and keep the values consistent.
- Do not tag, publish, or create a release without separate explicit permission.

## Safety

- Never commit, push, tag, or create PRs/releases unless explicitly asked.
- Never force-push, never `--no-verify`.
- Never confirm destructive dialogs (e.g. Manage Data delete) — open and cancel.
- Never log or commit secrets; `*.jks` / `*.apk` are gitignored (APKs ship via
  GitHub releases, not the repo).
- Evidence before claims: no "fixed" without the dump or build output proving it.
