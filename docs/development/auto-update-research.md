# Auto-Update Research: Timing, Signing, and Distribution

Status: research note for `feat/auto-update`; documentation only, no app-code
changes.
Date: 2026-12-04.
Branch: `research/auto-update-rollout`, a child of `feat/auto-update`.

This note answers the rollout questions that the field-level reference does not:
why Pocket polls every 12 hours, what the signed key does and does not do, how a
15-day interval would compare, how store-distributed apps handle updates, what
Pocket borrowed from Voxa, and why `main` contains `v1.8` examples before a v1.8
release exists.

The canonical pages remain:

- [Auto-update reference](auto-update.md) — constants, feed schema, policy, and
  runtime flow.
- [Auto-update design](auto-update-design.md) — why the updater is split into
  check, download, and install stages.
- [Publish a signed update feed](../releases/update-feed.md) — key generation,
  signing, publication, and verification.
- [Update Pocket in the app](../user/auto-update.md) — user-facing steps.
- [Auto-update rollout runbook](../releases/auto-update-rollout.md) — the four
  release blockers and the owner actions.

## Short answers

| Question | Answer |
|---|---|
| Does the signed key find updates? | No. The app polls one fixed feed URL. The key authenticates the response; it does not discover releases or tags. |
| Why 12 hours? | A product trade-off: a release is noticed within about a day without waking the network on every app start. It is not an Android requirement. |
| Is 15 days technically possible? | Yes, `JobScheduler` accepts a 15-day period, but the run time is not exact and Doze/App Standby can defer it. It is not recommended for security fixes, pause messages, or normal releases. |
| How do Instagram, WhatsApp, and Zomato update? | Publicly, Instagram and Zomato distribute through Google Play; WhatsApp offers Google Play and also serves a direct Android package. Play handles store updates; apps may optionally use Play Core in-app update prompts. No official custom signed-feed updater is documented for them. |
| What did Pocket take from Voxa? | The design: a signed static feed, Ed25519 envelope, serial/version/ABI/signer policy, 12-hour Android job, unmetered download, staged APK, and user-confirmed `PackageInstaller` install. Pocket did not take Voxa's Rust core, K1/K2 rotation, 24-hour due gate, ETag/backoff, release placeholder guard, or CI feed signing. |
| Why does `main` mention v1.8? | The docs restructure used v1.8 as the next-release example in a forward-looking APK naming convention. There is no v1.8 tag, GitHub release, APK, or feed. It is documentation debt, not evidence of a release. |

## What is implemented

The updater exists on `feat/auto-update`; it is not in the published v1.7 build.
The implementation is Kotlin, uses Tink for Ed25519 verification, and has no
Voxa source dependency.

| Stage | Current behavior | Main code |
|---|---|---|
| Schedule | Persisted `JobScheduler` job `7100`, every 12 hours, any network | `UpdateScheduler.kt`, `UpdateModels.kt` |
| Gate | Automatic checks wait 12 hours; manual checks use `force = true` | `UpdateCheckGate.kt`, `UpdateRepository.kt` |
| Check | HTTPS GET of one fixed `stable.json` URL; 64 KiB cap | `UpdateChecker.kt`, `HttpFetcher.kt` |
| Verify | Ed25519 signature over exact payload bytes; strict schema; unknown fields rejected | `UpdateFeedVerifier.kt`, `UpdateKeys.kt` |
| Policy | Paused, serial, `versionCode`, minimum supported version, ABI, installed signer | `UpdatePolicy.kt` |
| Download | Started only on an unmetered network; foreground service; `.part` file; exact size and SHA-256 | `UpdateDownloadService.kt`, `UpdateDownloader.kt` |
| Stage | Store the verified APK path, hash, signer, and feed serial in DataStore | `UpdateDownloadService.kt`, `PocketPrefs.kt` |
| Install | `PackageInstaller` session; Android's confirmation screen; no silent install | `UpdateInstaller.kt`, `InstallResultReceiver.kt` |
| UI | Automatic-update toggle, manual check, status, install action | `SettingsScreen.kt`, `SettingsViewModel.kt` |

The current baseline documented on the feature branch is 104 unit tests, 0
failures, 0 errors, plus a debug build and limited device checks. Full
download-to-install testing is blocked by the empty update key and the missing
feed; see the [rollout runbook](../releases/auto-update-rollout.md).

## Polling and signing are separate jobs

The shortest accurate description is:

```text
JobScheduler (every 12 h)
        |
        v
UpdateRepository gate (12 h, or manual force)
        |
        v
HTTPS GET https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
        |
        v
Ed25519 verify with the key pinned in UpdateKeys.kt
        |
        v
Strict payload parse -> serial/version/ABI/signer policy
        |
        v
Download on an unmetered network -> exact size + SHA-256 -> stage
        |
        v
User taps Install -> Android PackageInstaller confirmation
```

The key and the poll answer different questions:

| Mechanism | Question it answers | What it does not do |
|---|---|---|
| Polling the fixed URL | “Is there a new feed to read?” | It does not prove who wrote the feed, and it does not discover GitHub tags or releases. |
| Ed25519 signature | “Did the holder of the pinned private key sign these exact payload bytes?” | It does not find the feed, guarantee availability, hide metadata, or replace the APK signature check. |
| SHA-256 and exact size | “Are these the APK bytes the feed described?” | They do not prove the APK is installable over the current app. |
| Signer SHA-256 and Android installer | “Will this APK update this installed app?” | They do not make a malicious but correctly signed release safe; the release key is still the authority. |

A feed can be signed correctly and still be rejected: the schema may be wrong,
the serial may be stale, the version may not be newer, the ABI may not match, or
the signer may differ. A feed can also be absent: the current URL returns HTTP
404, and the app has nothing to verify.

### Why a signed feed instead of GitHub tags or the GitHub API

Pocket does not scan tags, call the GitHub releases API, or follow the “latest”
release. It reads one asset with a stable URL. That choice:

- avoids GitHub API rate limits and authentication;
- lets the feed carry pause messages, minimum-version rules, ABI assets, hashes,
  and the expected signer;
- lets the publisher update the offer without shipping a new client;
- gives the client a monotonic serial to reject stale offers;
- keeps the trust decision in the pinned key rather than in GitHub's release
  page.

The trade-off is operational: publishing an APK is not enough. The publisher
must also sign and upload `stable.json`, and a tag alone changes nothing. The
current `update-feed` release is missing, so the app cannot complete a real
check.

## The 12-hour job, precisely

### Constants and flow

`UpdateConfig.CHECK_INTERVAL_HOURS = 12` drives both the periodic job and the
automatic-check gate. `UPDATE_JOB_ID = 7100`. The job is scheduled with:

```kotlin
JobInfo.Builder(UpdateConfig.UPDATE_JOB_ID, component)
    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
    .setPeriodic(TimeUnit.HOURS.toMillis(UpdateConfig.CHECK_INTERVAL_HOURS))
    .setPersisted(true)
    .build()
```

`UpdateCheckGate` independently allows a check when:

- `force = true` (manual check);
- automatic updates are enabled;
- no previous check exists; or
- at least 12 hours have passed since the last check.

The job service runs `check(force = false)`. If an offer is available, it starts
the foreground download only when the network is unmetered; otherwise it posts
an available notification. A failed periodic check is silent and waits for the
next job. Manual checks use `force = true` and can run even when automatic
updates are off.

### What Android actually guarantees

Android's `setPeriodic` documentation is explicit:

> “Specify that this job should recur with the provided interval, not more than
> once per period. You have no control over when within this interval this job
> will be executed, only the guarantee that it will be executed at most once
> within this interval, as long as the constraints are satisfied. If the
> constraints are not satisfied within this interval, the job will wait until
> the constraints are satisfied.”

Source: [JobInfo.Builder.setPeriodic](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setPeriodic(long)).

That means 12 hours is not a promise that the check happens exactly every 12
hours. It is an upper bound on frequency, not a lower bound on punctuality. The
system may run the job later, batch it with other work, or defer it while the
device is in Doze or App Standby. Doze “prevents apps from accessing the network
and defers their jobs, syncs, and standard alarms”; see
[Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby).

`JobScheduler` also reports device-state deferrals as pending reasons, including
Doze, battery saver, memory, and thermal state; see
[JobScheduler](https://developer.android.com/reference/android/app/job/JobScheduler).
The platform enforces a minimum periodic interval through
[`JobInfo.getMinPeriodMillis()`](https://developer.android.com/reference/android/app/job/JobInfo#getMinPeriodMillis());
12 hours is well above it.

### How the job runs in practice

- `PocketApplication.onCreate()` calls `UpdateScheduler.sync()`.
- The scheduler reads the automatic-update toggle and schedules or cancels job
  `7100`.
- The manifest declares `RECEIVE_BOOT_COMPLETED`, and `setPersisted(true)` lets
  `JobScheduler` keep the job across reboot. There is no update-specific boot
  receiver.
- The job can start the app's `JobService` without the UI being open. A
  force-stopped app is the exception: Android blocks its jobs until the user
  launches it again.
- The check itself uses `NETWORK_TYPE_ANY` because the feed is a small JSON
  document. The APK download is the large operation and is restricted to an
  unmetered network.
- The foreground download service is separate from the job, so a ~33 MiB APK
  can outlive the job's execution window.

### Why 12 hours was chosen

The design page states the rationale directly: “A release can take up to a day to
be noticed” and “Avoids waking the network on every app start.” The 12-hour
number is a product trade-off between:

- release-discovery latency;
- battery and data use;
- GitHub request volume;
- the cost of a missed security fix or pause message; and
- the user's expectation that an app update does not require manual checking.

It is not derived from an Android limit, a Play policy, or a cryptographic
requirement. It also matches Voxa's Android job cadence, although Voxa uses a
12-hour job with a 24-hour network gate; Pocket simplified that to a 12-hour job
and a 12-hour gate. See [Voxa lineage](#voxa-lineage) below.

## 12 hours versus 15 days

A 15-day period is technically allowed; Android enforces a minimum periodic
interval, not a maximum. The comparison below is about product behavior, not
whether the API accepts the number.

| Concern | 12-hour check | 15-day check |
|---|---|---|
| Nominal automatic checks per device per year | About 730 | About 24 |
| Typical release-discovery latency | Up to about 12 hours, plus deferral | Up to about 15 days, plus deferral |
| Security-fix exposure | A fix is normally seen within a day | A fix can wait two weeks or more |
| Pause/withdrawal latency | A paused feed normally reaches clients within a day | A dangerous release can remain offered for two weeks |
| Battery/data | Small JSON check twice a day; no measured battery benchmark in this repo | Fewer checks, but the savings are unmeasured |
| GitHub/CDN load | More requests, still small | Fewer requests |
| User expectation | “The app checks regularly” | “The app may be abandoned or stale” |
| Doze/App Standby | Can delay a check | Can delay a check; 15 days is not an exact guarantee |
| Manual fallback | Immediate | Immediate, but only for users who know to tap it |
| Operational mistake | A bad feed is noticed relatively quickly | A bad feed can persist for weeks |

### Recommendation

Keep 12 hours for the first release. If the concern is battery or request volume,
24 hours is the more defensible next step; 15 days is not recommended for a
personal-finance app because it stretches both security-fix delivery and the
emergency pause path. The feed is small, and the download already waits for an
unmetered network.

A 15-day interval would only make sense if all of the following were true:

- releases and security fixes are rare;
- the publisher accepts that a pause message may take weeks to reach automatic
  clients;
- the app prominently prompts users to check manually;
- the team has measured that 12-hour checks cause a real battery or data problem.

None of those conditions is established here. The comparison is research only;
no interval change is made in this branch.

### If a 15-day interval is ever tried

- Change `CHECK_INTERVAL_HOURS` once; it drives both the job and the gate.
- Re-test the job registration and the gate. The tests read the constant, so they
  follow the new value, but the timing behavior and device deferral still need a
  real check.
- Re-check Doze and App Standby behavior; a 15-day job can drift beyond 15 days.
- Keep the manual check path and the pause/resume feed flow.
- Measure battery and request volume before claiming a saving.
- Do not describe 15 days as an exact schedule; Android does not provide one.

## How other Android apps handle this

There are two public platform paths for Play-distributed apps:

1. **Google Play auto-update.** The user chooses “Update all apps over Wi-Fi or
   mobile data,” “Update over Wi-Fi only,” or “Don't auto-update apps.” Google
   Play prioritizes updates and tries Wi-Fi first. See
   [Update apps on Android](https://support.google.com/googleplay/answer/113412?hl=en).
2. **Play Core in-app updates.** An app can prompt an active user with a flexible
   or immediate flow. Google Play handles the download and installation; the
   immediate flow restarts the app. The feature is for Play-distributed apps and
   is a Play Core library feature. See
   [In-app updates](https://developer.android.com/guide/playcore/in-app-updates)
   and the [Play Core overview](https://developer.android.com/guide/playcore).

Neither path is a Pocket-style signed feed. The store owns discovery, download,
signature trust, and installation.

| App | Public evidence | What it supports | Inference and limit |
|---|---|---|---|
| Instagram | [Google Play listing](https://play.google.com/store/apps/details?id=com.instagram.android); Play auto-update and Play Core docs | Public Android distribution is through Google Play; Play can auto-update it and the app can optionally use Play Core prompts | No official custom APK updater is documented. Whether Instagram calls Play Core in-app update APIs is not public. |
| WhatsApp | [Official mobile download page](https://www.whatsapp.com/download/mobile); [Google Play listing](https://play.google.com/store/apps/details?id=com.whatsapp) | The official page offers Google Play, and WhatsApp serves a direct Android package at an official endpoint | For Play installs, Play handles updates. For sideloaded copies, the official path is downloading the current package, not a signed feed. No public custom feed updater is documented. |
| Zomato | [Google Play listing](https://play.google.com/store/apps/details?id=com.application.zomato); Play auto-update and Play Core docs | Public Android distribution is through Google Play; Play can auto-update it | No official direct-APK updater is documented. Internal update prompts are not public evidence. |
| Pocket | This repo: sideloaded APK, no Play distribution | Needs its own discovery, trust, download, and install path | Uses a signed feed, a 12-hour job, unmetered download, and `PackageInstaller`; this is the sideload equivalent of the store paths. |

On 2026-12-04, the official WhatsApp direct endpoint
`https://www.whatsapp.com/android/current/WhatsApp.apk` returned `200` with
`Content-Type: application/vnd.android.package-archive`. That is evidence of a
direct package path, not evidence of a custom feed or of its internal update
logic.

### Public evidence versus inference

The public sources support the distribution and update *surface*: these apps are
on Google Play, Play has auto-update controls, and Play Core provides optional
in-app update flows. They do not expose the apps' private scheduling code,
server behavior, or whether a particular app uses Play Core. Statements about
those internals would be guesses.

The safe conclusion is:

- Play-distributed apps can rely on Play auto-update, Play Core in-app updates,
  or both.
- WhatsApp additionally serves a direct Android package; sideloaded users must
  obtain a new package rather than relying on Play.
- Pocket cannot use Play Core while it is distributed as a GitHub APK. Its
  signed feed is a deliberate sideload solution, not a claim that Instagram,
  WhatsApp, or Zomato use the same mechanism.

## Voxa lineage

Voxa is the closest reference implementation available in this workspace
(`ref/voxa`, a local reference checkout, not part of Pocket's build). Pocket's
updater follows the same architecture and threat model, but it is an independent
Kotlin implementation. No Voxa source is imported into Pocket.

### What Pocket took

| Area | Voxa design | Pocket implementation |
|---|---|---|
| Core idea | A static signed feed on a GitHub `update-feed` prerelease; the app polls it | Same idea, fixed `stable.json` URL on the `update-feed` prerelease |
| Envelope | Ed25519 signature over exact payload bytes; key ID; Base64 payload/signature; verify before parse | Same, with `keyId` / `payload` / `signature` field names |
| Replay and version policy | Monotonic serial; Android `versionCode`; never offer same/older | Same concepts: serial, `versionCode`, `minSupportedVersionCode` |
| Paused feed | Kill switch that withdraws offers | Same `paused` / `message` behavior |
| ABI selection | Device ABI order, then universal fallback | Same `Build.SUPPORTED_ABIS` order and `universal` fallback |
| Signer policy | Compare the APK certificate with the installed app | Same `signerSha256` check before download |
| Download | Unmetered network; capped; exact hash and size; staged file | Same, with a foreground service and a `.part` file |
| Install | `PackageInstaller`; explicit user confirmation; no silent install | Same |
| UI | Manual check, status, ready-to-install action | Same in Settings |
| Cadence | Android job every 12 hours; core gates automatic network checks to once a day | 12-hour job and 12-hour gate; simpler than Voxa's due-time state machine |

### What Pocket did not take

| Voxa safeguard | Pocket status | Consequence |
|---|---|---|
| Rust `voxa-update` core shared by desktop and Android | Kotlin implementation only | Simpler build; policy must be maintained in Kotlin |
| K1/K2 update keys with a rotation plan | One pinned key; no rotation or revocation | A key loss or leak requires shipping a new client; no feed-driven recovery |
| Release build refuses placeholder keys | Empty key fails closed, but there is no release-build guard | A release could ship with an unusable updater; this is a current blocker |
| 24-hour due gate plus per-install time slot | 12-hour gate for every install | More checks; no per-install jitter |
| ETag / `If-None-Match` and 304 caching | Not implemented | Every due check downloads the feed body |
| 1-hour / 4-hour / next-day failure backoff | No retry backoff | A failed check waits for the next job |
| Manual check rate limit (once a minute) | Manual `force = true` has no rate limit | Repeated taps can hit the feed |
| Re-verify the staged file immediately before install | Not implemented | Relies on the earlier hash check and Android's installer |
| Quick feed confirmation before install | Not implemented | A paused feed does not withdraw an already-staged APK |
| Rejected-file memory | Not implemented | A bad APK can be offered again after the feed changes |
| CI feed signing | Manual feed publication | More operator steps and more room for a signing mistake |

The borrowed part is the *design*, not a line-for-line port. Pocket's field
names, nesting, limits, and code are its own. The Voxa reference is useful
because it documents the failure modes that Pocket's simpler version has not yet
covered.

### Why the simplification is reasonable for the first release

Pocket needs a correct, auditable sideload updater, not Voxa's full multi-platform
state machine. The first release can be simpler if it fails closed and keeps the
user in the install loop. The missing safeguards are still real:

- one key means no rotation path;
- no release guard means an empty key can ship;
- no backoff means a broken network waits for the next job;
- no pre-install re-check means a staged APK survives a paused feed.

Those are release and follow-up decisions, not reasons to remove the signature
or hash checks.

## Main branch audit: the v1.8 references

### Current facts

| Check | Result |
|---|---|
| `main` / `origin/main` | `6af9635` |
| App version on `main` | `versionName = "1.7"`, `versionCode = 8` |
| Tags | `v1.0` through `v1.7`; no `v1.8` |
| GitHub releases | v1.0 through v1.7; latest is v1.7 |
| `v1.8` tag or release | None found |
| Update feed URL | HTTP 404 |
| `update-feed` release | Not present |
| Feature branch position | `feat/auto-update` is 37 commits ahead of `main`, 0 behind; `main` has no update package |

The feature branch includes `main`'s documentation. There is no merge conflict
with the v1.8 docs; the feature branch adds the updater and its docs on top.

### Where v1.8 appears

`git grep` on `main` finds v1.8 in three documentation files:

| File | Examples | Assessment |
|---|---|---|
| `INSTALL.md` | APK table at lines 11–14; checksum and `adb install` examples at lines 42–72 | Forward-looking examples. The prose at lines 16–19 says the current v1.7 release uses `Pocket-v1.7-release.apk` and new builds use the convention. The table is still misleading because it lists files that do not exist. |
| `docs/releases/apk-naming.md` | Naming table and rules at lines 10–33 | A convention for future releases. It explicitly says “the convention above starts with the next release,” so v1.8 is a planned example, not a published artifact. |
| `docs/restructure-proposal.md` | Naming table at lines 116–120; SemVer examples at line 125; decision list at lines 270–271 | The original docs/release-structure proposal. It is a plan, not release notes. |

The feature branch's own examples in `docs/development/auto-update.md` and
`docs/releases/update-feed.md` also use v1.8 in example payloads and commands.
Those are examples rather than release claims, but they are not consistently
labeled either; the `main` docs are the ones that matter for the install path.

### Why it happened

The docs restructure was written on 2026-12-04, before the updater branch merged.
The commit history suggests the authors needed a concrete “next version” for a
naming convention and chose v1.8. The commits are:

| Commit | Time | Subject |
|---|---|---|
| `e35dc66` | 2026-12-04 10:22:09 +05:30 | `docs: propose docs and release structure` |
| `e390200` | 2026-12-04 10:28:36 +05:30 | `docs: add install guide` |
| `cf23c83` | 2026-12-04 10:28:37 +05:30 | `docs: add APK naming convention` |

The v1.8 name was a forward-looking example, not a release claim. The prose in
`INSTALL.md` and `apk-naming.md` says the current release is v1.7 and the new
convention starts with the next release. But a reader who scans the table or
copies the `adb install` command can reasonably think v1.8 exists.

### Is it a release blocker?

No. It is documentation debt, and it does not affect the app or the updater. It
does not explain the missing update feed or the empty key. It should be corrected
before the docs are treated as an accurate install guide.

### Recommended correction

Do this on a separate docs branch, not by tagging v1.8:

1. In `INSTALL.md`, use the current `Pocket-v1.7-release.apk` in the
   copy-paste commands, or use a clear placeholder such as
   `Pocket-v<version>-universal.apk`; label v1.8 as “planned, not published” if
   it must stay as an example.
2. In `docs/releases/apk-naming.md`, mark the v1.8 table as the planned next
   release, or replace it with a version placeholder. Keep the v1.7 historical
   note.
3. In `docs/restructure-proposal.md`, leave the historical proposal intact but
   add a dated note that v1.8 was an example and no v1.8 release exists.
4. Do not create a v1.8 tag, release, or APK just to make the examples true.
5. If a v1.8 release is actually planned, bump `versionCode` and `versionName`
   only with explicit owner approval, build and sign the APK, publish it, and
   then update the docs with real values.

The underlying state is consistent: v1.7 is the latest release, and v1.8 is a
future example. The wording does not make that obvious to a reader who does not
inspect the git history.

## Recommendations

1. **Keep the 12-hour check for the first release.** It is a reasonable
   discovery/pause latency for a sideloaded finance app. If battery or request
   volume becomes a measured problem, try 24 hours before 15 days.
2. **Fix the v1.8 documentation examples on a separate docs branch.** Do not tag
   or release v1.8 to satisfy a naming example.
3. **Resolve the four rollout blockers in order:** provision the update public
   key, publish the signed feed, complete the old-to-new install test, and move
   the release signing credentials out of source. The exact owner actions are in
   the [rollout runbook](../releases/auto-update-rollout.md).
4. **Do not weaken the checks to make the missing feed easier to test.** A
   local test feed or a debug-only key would be a code change with its own review;
   the current build intentionally fails closed.
5. **Treat the Voxa safeguards as follow-up work, not first-release
   requirements.** Key rotation, a release placeholder guard, ETag caching,
   backoff, and a pre-install feed check are the most valuable next additions.
6. **Measure before claiming battery savings.** This note compares request
   counts, not measured device battery life.

## Sources and evidence

Primary platform sources:

- [Android `JobInfo.Builder.setPeriodic`](https://developer.android.com/reference/android/app/job/JobInfo.Builder#setPeriodic(long)) — periodic jobs run at most once per period; the system controls the exact time; unsatisfied constraints wait.
- [Android `JobInfo.getMinPeriodMillis`](https://developer.android.com/reference/android/app/job/JobInfo#getMinPeriodMillis()) — minimum periodic interval.
- [Android `JobScheduler`](https://developer.android.com/reference/android/app/job/JobScheduler) — pending reasons include device state, Doze, battery saver, and scheduler optimization.
- [Doze and App Standby](https://developer.android.com/training/monitoring-device-state/doze-standby) — Doze defers jobs and network access; App Standby defers background network activity.
- [Google Play in-app updates](https://developer.android.com/guide/playcore/in-app-updates) — flexible and immediate flows; Google Play handles download/installation, and the immediate flow restarts the app.
- [Google Play Core libraries](https://developer.android.com/guide/playcore) — the app's runtime interface with Google Play.
- [Update apps on Android](https://support.google.com/googleplay/answer/113412?hl=en) — auto-update options and Wi-Fi preference.
- [WhatsApp mobile download](https://www.whatsapp.com/download/mobile) — official Google Play and direct Android package paths.
- [Instagram on Google Play](https://play.google.com/store/apps/details?id=com.instagram.android) and [Zomato on Google Play](https://play.google.com/store/apps/details?id=com.application.zomato) — public Android distribution.

Local evidence:

- `app/src/main/java/in/pocket/pocket/update/UpdateModels.kt` — feed URL, 12-hour constant, job ID, limits.
- `app/src/main/java/in/pocket/pocket/update/UpdateScheduler.kt` — persisted periodic job.
- `app/src/main/java/in/pocket/pocket/update/UpdateCheckGate.kt` — 12-hour gate.
- `app/src/main/java/in/pocket/pocket/update/UpdateKeys.kt` — empty `PUBLIC_KEY_BASE64`.
- `app/src/main/java/in/pocket/pocket/update/UpdateFeedVerifier.kt` — Ed25519 and strict schema.
- `app/src/main/java/in/pocket/pocket/update/UpdatePolicy.kt` — serial, version, ABI, signer.
- `app/src/main/java/in/pocket/pocket/update/UpdateDownloadService.kt` and `UpdateDownloader.kt` — unmetered download, size/hash checks, staging.
- `app/src/main/java/in/pocket/pocket/update/UpdateInstaller.kt` — `PackageInstaller` and user confirmation.
- `app/build.gradle.kts` — version 1.7 / code 8 and hardcoded release signing credentials.
- `INSTALL.md`, `docs/releases/apk-naming.md`, `docs/restructure-proposal.md` — v1.8 examples on `main`.
- `ref/voxa/docs/updates.md`, `ref/voxa/docs/update-keys.md`, `ref/voxa/core/voxa-update/`, and `ref/voxa/android/.../Updater.kt` — Voxa comparison (local reference checkout; not part of Pocket's build).

Evidence commands used for the main-branch audit:

```text
git rev-parse main                  -> 6af9635
git rev-list --left-right --count main...feat/auto-update -> 0 37
git tag --list                      -> v1.0 ... v1.7
curl -L .../releases/download/update-feed/stable.json -> HTTP 404
curl -L .../releases/latest         -> v1.7
```

The public-app statements are limited to public distribution and update surfaces.
No claim is made about the private implementation of Instagram, WhatsApp, or
Zomato.
