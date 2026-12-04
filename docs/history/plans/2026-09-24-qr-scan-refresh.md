# QR-Scan Test APK Plan (frozen branch, no sync)

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a test APK from the `qr-scan` branch exactly as it was left (commit `4ccea0a`), with zero updates from `main`, and stage it as `releases/Pocket-V0.0-qr-test-release.apk` for merchant-QR testing.

**Architecture:** Checkout `qr-scan`, change nothing, `assembleRelease`, smoke-boot it on the emulator, copy the APK into `releases/` (gitignored — survives branch switches), return to `main`. The APK deliberately lacks everything built after the branch point (subcategories, performance fixes, new icons, new settings).

**Tech Stack:** qr-scan tree as committed (Kotlin, Room v2 + payment tables, CameraX 1.4.1, ML Kit 17.3.0, navigation-compose 2.8.x).

**Spec:** Owner directive 2026-09-24 (refactored): no sync with main, build qr-scan as-dropped, stage on main as V0.0, enable merchant-QR testing.

## Global Constraints

- ZERO code changes on `qr-scan` (no merge, no rebase, no edits, no version bumps).
- Do NOT touch `main` except the APK file placement (untracked, ignored).
- Never force-push, never `--no-verify`.
- The `sign`/NPCI blocker is unchanged; this build is for TESTING merchant QRs, not a production path.

---

### Task 1: Build qr-scan untouched

- [x] **Step 1: Switch and verify pristine state**

```bash
git checkout qr-scan
git status --short   # expect: clean (only stray *.log, which are gitignored)
```

- [x] **Step 2: Release build, no modifications**

```bash
./gradlew assembleRelease
```

Expected: `BUILD SUCCESSFUL`, APK at
`app/build/outputs/apk/release/app-release.apk` (~35 MB heavier than main —
ML Kit bundled model).

### Task 2: Smoke-test boot on emulator (no merchant QR available headless)

- [x] **Step 1: Fresh debug install and launch**

```bash
adb -s emulator-5554 uninstall in.marxen.pocket
./gradlew installDebug
adb -s emulator-5554 shell am start -n in.marxen.pocket/.MainActivity
```

Expected: boots to Welcome/Splash with no crash on launch (catches schema or
startup breakage immediately). Pass Welcome via Skip (540,1790).

- [x] **Step 2: Reach the scan entry point**

Drive to the QR scanner entry (FAB/scan button per `PocketNavHost.kt` on this
branch), confirm the CameraX screen or permission prompt appears. Do NOT
attempt headless scanning — camera needs a human. Back out.

### Task 3: Stage the artifact on main

- [x] **Step 1: Copy and return**

```bash
cp app/build/outputs/apk/release/app-release.apk releases/Pocket-V0.0-qr-test-release.apk
git checkout main   # releases/ is gitignored — file survives the switch
```

Expected: `releases/Pocket-V0.0-qr-test-release.apk` present on `main`, `git status`
shows no APK (ignored).

### Task 4: Hand over merchant-QR manual test

Cannot be automated (needs physical camera + real merchant QR). Owner runs on
their phone:

- [x] **Step 1: Back up production data** (Settings → Backup) — mandatory,
  because install requires uninstall-first (same applicationId, test build
  must not silently downgrade production data).
- [x] **Step 2: Uninstall production app, install `Pocket-V0.0-qr-test-release.apk`.**
- [x] **Step 3: Scan a merchant QR** (shop/UPI-verified sticker, NOT personal
  QR) and record: VPA parsed? name shown? category suggested? which PSP opened?
  exact PSP error/success text? callback returned to Pocket?
- [x] **Step 4: Report results** against `docs/history/context/qr-scan-perplexity-context.md`
  Q1–Q5 for the deep-research loop.

## Self-Review

1. Spec coverage: frozen build (T1) ✓, boot smoke test (T2) ✓, APK on main as
   V0.0 (T3) ✓, merchant-QR enablement (T4) ✓, no version changes ✓, no main
   code changes ✓.
2. Placeholder scan: exact commands, exact coordinates strategy, exact
   expectations — no TBD/TODO.
3. Type consistency: N/A (zero code changes; operations-only plan).
