# Auto-Update Rollout Runbook

Status: completed for v1.8 / versionCode 9 on 2026-12-05. All four blockers are
closed; implementation, end-to-end testing, and release publication are on
`feat/auto-update` and `main`.
Date: 2026-12-05 (original runbook: 2026-12-04).
Branch: `research/auto-update-rollout` (merged); implementation on
`feat/auto-update`.

This page turns the four known release blockers into owner actions. It does not
replace the canonical instructions:

- [Auto-update reference](../development/auto-update.md) — exact feed schema,
  policy, and runtime behavior.
- [Auto-update design](../development/auto-update-design.md) — why the updater
  is split into check, download, and install.
- [Publish a signed update feed](update-feed.md) — full key generation, signing,
  publication, and verification steps.
- [APK naming](apk-naming.md) — artifact names and release checklist.
- [Auto-update research](../development/auto-update-research.md) — timing,
  signing, industry comparison, Voxa lineage, and the v1.8 audit.

## Release gate

All four blockers are closed. The table below records the state before
implementation and stays as an audit trail; the resolution is recorded in the
next section.

| # | Blocker | Current evidence | Owner action | Where |
|---|---|---|---|---|
| 1 | Update public key is empty | `UpdateKeys.PUBLIC_KEY_BASE64 = ""`; a build from this branch fails every real feed with `Unknown update signing key` | Generate the Ed25519 key pair, keep the private key offline, paste the raw 32-byte public key | `app/src/main/java/in/pocket/pocket/update/UpdateKeys.kt` line 14 |
| 2 | `update-feed` / `stable.json` is missing | The feed URL returns HTTP 404; no `update-feed` GitHub release | Create the prerelease, sign `stable.json`, upload it, and verify the published URL | GitHub release `update-feed`; steps in [update-feed.md](update-feed.md) |
| 3 | End-to-end install is untested | No real key and no feed, so no download-to-install run is possible | After 1 and 2, install an older signed build, publish a newer signed build, and run the test matrix below | Device/emulator; [update-feed.md](update-feed.md) step 7 |
| 4 | Release signing credentials are hardcoded | `app/build.gradle.kts` lines 22–25 contain the keystore path, alias, and password literals | Move them to protected Gradle properties or environment/CI secrets; keep the same certificate | `app/build.gradle.kts` lines 20–25; local Gradle properties or CI secrets |

The owner approved `versionName = "1.8"` and `versionCode = 9` on 2026-12-04.
The bump and release happen on `feat/auto-update` only after all four blockers
close and the parent branch merges to `main`. This child branch remains
documentation-only.

## Resolution

| # | Blocker | Resolution | Evidence |
|---|---|---|---|
| 1 | Empty update key | Pinned key `pocket-update-2026-01` with the raw 32-byte Ed25519 public key. Private key is outside the repository in `~/.pocket-keys`. | `UpdateKeysTest` accepts the real signature and rejects a wrong key; the signed feed verifies. |
| 2 | Missing feed | `update-feed` prerelease with signed `stable.json`; serial `2` points at the tested v1.8 APK. | Published feed is byte-identical, 678-byte payload, 64-byte signature, HTTP 200. |
| 3 | Untested install | Tested v1.7 updater build (8) → v1.8 (9) on `emulator-5554`, including cancel and retry. | Installer dialog appeared; data (`₹123.45` Food) survived; Settings shows 1.8; **Pocket updated** notification posted. |
| 4 | Hardcoded signing | Moved to `POCKET_RELEASE_*` Gradle properties/environment values. | Missing values fail `:app:packageRelease`; certificate SHA-256 matches v1.7. |

The tested APK is reused for the final v1.8 release, so the published bytes and
the end-to-end evidence stay identical. The stable feed is republished with a
higher serial after the final release points at the `v1.8` asset.

## Pre-implementation state snapshot

Snapshot taken before implementation and before this child merged into the
parent; the Resolution section above records the final result.

| Check | Result |
|---|---|
| `main` / `origin/main` | `6af9635` |
| `feat/auto-update` | 37 commits ahead of `main`, 0 behind |
| App version | 1.7 / 8 (pre-bump) |
| Approved target | 1.8 / 9 |
| Tags | v1.0 through v1.7 |
| GitHub releases | v1.0 through v1.7; latest is v1.7 |
| `update-feed` release | Missing |
| Feed URL | HTTP 404 |
| Update key | Empty placeholder |
| Full E2E install | Blocked by the key and feed |

v1.8 is no longer only a documentation example: it is the approved next
release. The pre-approval audit remains in the
[research note](../development/auto-update-research.md#main-branch-audit-the-v18-references).

## Blocker 1: Provision the update public key

### What is wrong

`UpdateKeys.kt` pins the key ID `pocket-update-2026-01` but leaves the public key
empty:

```kotlin
const val KEY_ID = "pocket-update-2026-01"
private const val PUBLIC_KEY_BASE64 = ""
```

`UpdateKeys.publicKeys()` returns an empty map while the value is blank. The
verifier therefore cannot find the envelope's key ID and fails with
`Unknown update signing key`. The failure is intentional: an empty key must never
mean “accept anything.”

### What must be done

The owner approved key generation on 2026-12-04. The private key still stays
outside the repository and must never be printed or committed.

1. Generate an Ed25519 key pair outside the repository, in a protected directory:

   ```bash
   mkdir -p ~/pocket-keys
   cd ~/pocket-keys
   openssl genpkey -algorithm ED25519 -out pocket-update-private.pem
   chmod 600 pocket-update-private.pem
   openssl pkey -in pocket-update-private.pem -pubout -out pocket-update-public.pem
   ```

2. Derive the **raw 32-byte** public key and Base64-encode it:

   ```bash
   openssl pkey -in pocket-update-private.pem \
     -pubout -outform DER | tail -c 32 | base64 | tr -d '\n'
   ```

3. Paste the result into `PUBLIC_KEY_BASE64` in
   `app/src/main/java/in/pocket/pocket/update/UpdateKeys.kt` line 14. Keep
   `KEY_ID` equal to the feed envelope's `keyId`.

4. Back up the private key offline. Do not commit it or copy it into the app.
   Do not store it as a plain repository secret. If CI signing is used later,
   put it in a protected environment with restricted access and an approval
   gate. If it is lost, existing clients cannot trust new feeds. If it leaks, an
   attacker can sign a feed that existing clients would accept.

5. Build and install a client containing the new public key **before** publishing
   a feed signed by that key. A build from this branch with the empty key cannot
   verify anything; the published v1.7 has no updater at all.

### Where to update

- Public key: `app/src/main/java/in/pocket/pocket/update/UpdateKeys.kt` line 14.
- Key ID: same file, line 12; it must match the feed envelope.
- Private key: outside the repository, owner-controlled; never in git.
- Full procedure: [Publish a signed update feed](update-feed.md), step 1.

### Acceptance

- `PUBLIC_KEY_BASE64` decodes to exactly 32 bytes.
- `KEY_ID` matches the feed.
- A unit test or a local verifier accepts a feed signed by the matching private
  key and rejects a feed signed by a different key.
- The client with the key is installed before the first real feed is published.

### Risks and limits

Pocket currently pins one key. There is no feed-driven rotation or revocation.
A key compromise requires shipping a new client that trusts the new key; until
then, the old key remains the authority. Do not generate a second key “just in
case” without a rotation plan.

## Blocker 2: Publish the signed feed

### What is wrong

The app reads:

```text
https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
```

That URL currently returns HTTP 404 because the `update-feed` release or its
`stable.json` asset does not exist. A check cannot distinguish “no feed” from
“no update” beyond reporting a failure; the app does not download anything.

The feed is separate from the APK release. APKs live on a versioned release;
`stable.json` lives on the `update-feed` prerelease. The feed must point at the
published APK bytes, not at local build output.

### What must be done

The owner authorized feed publication on 2026-12-04. The private key stays
outside the repository; only the signed envelope is uploaded.

1. Build and sign the release APK(s) with the existing release certificate.
   Record the exact byte size, SHA-256, signing-certificate SHA-256, and public
   asset URL.
2. Create `payload.json` with the exact bytes that will be signed. Use the field
   contract in [auto-update.md](../development/auto-update.md) and the complete
   example in [update-feed.md](update-feed.md). At minimum:
   - `schema` is `1`;
   - `channel` is `stable`;
   - `serial` is higher than the last serial committed by the app;
   - `versionCode` is higher than the installed version;
   - every asset has the correct ABI, HTTPS GitHub URL, exact size, SHA-256, and
     signer SHA-256;
   - `paused` is `false` for a normal offer.
3. Sign the exact payload bytes with the private key:

   ```bash
   openssl pkeyutl -sign \
     -inkey pocket-update-private.pem \
     -rawin \
     -in payload.json \
     -out payload.sig
   ```

4. Verify the signature before publishing:

   ```bash
   openssl pkeyutl -verify \
     -pubin \
     -inkey pocket-update-public.pem \
     -rawin \
     -in payload.json \
     -sigfile payload.sig
   ```

5. Build `stable.json` as the envelope:

   ```json
   {
     "keyId": "pocket-update-2026-01",
     "payload": "BASE64_OF_EXACT_PAYLOAD_BYTES",
     "signature": "BASE64_OF_64_BYTE_SIGNATURE"
   }
   ```

   Use standard Base64 with padding. The payload must be byte-for-byte the file
   that was signed; do not reformat it after signing.

6. Create the `update-feed` prerelease and upload `stable.json`:

   ```bash
   gh release create update-feed \
     --prerelease \
     --latest=false \
     --title "Update feed" \
     --notes "Signed update feeds. Not a release."
   gh release upload update-feed stable.json --clobber
   ```

7. Verify the published asset, not the local copy:

   ```bash
   curl -L -sS -o /tmp/stable.json \
     https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
   curl -L -sS -o /dev/null -w '%{http_code}\n' \
     https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
   ```

   The status must be `200`. Decode the payload, verify the signature, download
   each APK URL, and compare the exact size, SHA-256, and `apksigner` signer with
   the feed.

### Where to update

- GitHub release: `update-feed`, marked **prerelease**, asset name `stable.json`.
- Feed URL is compiled into `UpdateModels.kt`; do not rename the asset or move it
  to a versioned release without a client change.
- Full commands and troubleshooting: [update-feed.md](update-feed.md).
- APK names: [apk-naming.md](apk-naming.md).

### Acceptance

- The published feed URL returns `200`, not `404`.
- The envelope's `keyId` matches `UpdateKeys.KEY_ID`.
- The decoded payload matches the signed bytes exactly.
- The signature verifies with the public key.
- The feed's `serial`, `versionCode`, size, SHA-256, and signer are correct for
  the published APK.
- `releases/latest` still points at the normal APK release, not the feed
  prerelease.

### Risks and limits

- A feed is not a release. It can be updated independently, but it must always
  point at immutable published bytes.
- A paused feed withdraws new offers but does not delete an APK already staged on
  a device. Publish the pause message and communicate the limitation.
- A normal (non-paused) feed with a lower serial is rejected by the client. A
  paused feed bypasses the serial/version policy by design, so still increment
  the serial for pause and resume messages; otherwise a paused feed can lower
  the stored serial. Increment the serial for every new offer.
- Do not put the private key, keystore, passwords, or APK in git.

## Blocker 3: Complete the end-to-end install test

### What is wrong

The current verification is mostly unit-level: signature, policy, gate, and
download checks. A real check cannot succeed because the public key is empty and
the feed is missing. A full download-to-install run therefore cannot be
completed yet.

### Prerequisites

- Blocker 1 closed: the client contains the real public key.
- Blocker 2 closed: the signed feed is published and reachable.
- Two signed APKs with the **same certificate** and different `versionCode`
  values. The older build is installed first; the newer build is offered by the
  feed.
- A device or emulator with network access, notification permission, and the
  “install unknown apps” permission available.
- The feed's `signerSha256` must match the certificate of the installed build.
- The feed's APK URLs must be public and point at the published bytes.

### Test matrix

| Test | Setup | Expected result |
|---|---|---|
| Happy path | Install older signed build; feed offers newer build; Wi-Fi/unmetered | Manual check offers the update, downloads, verifies size/hash, stages it, and opens Android's installer after the user taps Install |
| Install confirmation | Tap Install | Android shows its confirmation; cancel leaves the old version and the staged APK; confirm installs the new version |
| Data preservation | Add data in the old build, then update | Data survives the in-place update |
| Automatic check | Leave the app and let job `7100` run, or force the job on a test device | The job checks without the UI; a metered network posts an available notification instead of downloading |
| Metered network | Use mobile data or a metered network | Check can complete; download waits for an unmetered network; the UI explains “Connect to Wi-Fi” |
| Paused feed | Publish `paused: true` with a higher serial | Manual check shows the pause message; no new offer is downloaded; an already-staged APK is not deleted (current limitation) |
| Missing feed | Point at a missing URL only in a test build, or remove the feed temporarily | Check reports a failure; no crash; no download |
| Bad key | Sign with a different key, or use an unknown `keyId` | Verification fails closed; no download |
| Tampered payload | Change one byte after signing | Signature verification fails; no download |
| Wrong hash/size | Publish a feed whose size or SHA-256 does not match the APK | Download fails; partial file is deleted; no install |
| Signer mismatch | Publish a feed whose `signerSha256` differs from the installed app | Offer is rejected before download |
| Older version | Feed offers the same or lower `versionCode` | `UpToDate`; no offer |
| ABI mismatch | Feed has no matching ABI and no universal APK | `No compatible APK`; no download |

### Suggested device evidence

Capture enough evidence to prove the claim, not just a screenshot of the final
screen:

```bash
# Installed version before the test
adb shell dumpsys package in.marxen.pocket | grep -E 'versionName|versionCode'

# Job registration (after app launch)
adb shell dumpsys jobscheduler | grep -A 8 -B 2 'in.marxen.pocket'

# Published feed status and bytes
curl -L -sS -o /dev/null -w '%{http_code}\n' \
  https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json

# APK certificate and hash
apksigner verify --print-certs Pocket-vX.Y-universal.apk
sha256sum Pocket-vX.Y-universal.apk
```

Also record:

- the Settings status before and after the check;
- the download notification and the ready notification;
- the Android installer confirmation;
- the installed version after confirmation;
- the app data still present after the update;
- the paused-feed status and the staged-APK behavior;
- any failure message for the 404, bad key, bad hash, and signer-mismatch cases.

### Where to update

- Test on a device/emulator; no app code change is required for the happy path.
- If a local test feed is desired, it needs a debug-only override and a separate
  review. Do not add a release-visible override or weaken the key check to make
  testing easier.
- The canonical publication checklist is [update-feed.md](update-feed.md),
  “Verify the published feed.”

### Acceptance

- Old build → new build succeeds through the in-app path on a real device.
- The installed `versionCode` and `versionName` change to the new values.
- Data survives.
- The failure cases fail closed and do not crash.
- The paused feed is visible and does not create a new offer.
- The evidence is attached to the release PR or release notes.

### Why this is blocked now

There is no real public key and no published feed. The app deliberately cannot
fall back to “trust anything” to make the test pass. Close blockers 1 and 2 first;
then this blocker becomes an execution task, not a code change.

## Blocker 4: Move release signing credentials out of source

### What is wrong

`app/build.gradle.kts` currently contains the release signing configuration with
literal credentials:

```kotlin
signingConfigs {
    create("release") {
        storeFile = file("pocket-release.jks")
        storePassword = "..."   // line 23
        keyAlias = "pocket"
        keyPassword = "..."     // line 25
    }
}
```

The password literals are in source and in git history. The keystore itself is
gitignored, but that does not make the password safe. A release build should read
the keystore path and passwords from protected local configuration or CI secrets,
and it should fail clearly when they are missing.

### What must be done

The owner approved keeping the existing certificate and moving the credentials
to protected configuration on 2026-12-04.

1. Keep the existing release certificate for update continuity. Android only
   installs an APK over an existing app when the signing certificate matches.
   Do not generate a new keystore casually; that breaks in-place updates for
   existing users.
2. Move the four values out of `app/build.gradle.kts`:
   - store file path;
   - store password;
   - key alias;
   - key password.
3. Load them from Gradle properties or environment variables, for example:
   - local, gitignored `~/.gradle/gradle.properties`:
     `POCKET_RELEASE_STORE_FILE`, `POCKET_RELEASE_STORE_PASSWORD`,
     `POCKET_RELEASE_KEY_ALIAS`, `POCKET_RELEASE_KEY_PASSWORD`;
   - CI: protected environment secrets with the same names.
4. Make the release build fail if any value is missing. Do not silently fall
   back to a debug key or an empty password.
5. Confirm the keystore is not tracked:

   ```bash
   git check-ignore -v app/pocket-release.jks
   git ls-files | grep -E '\.(jks|keystore)$' || true
   ```

6. Do not print the values in Gradle output, CI logs, or documentation.
7. Treat the current password as exposed because it is in git history. Removing
   the line does not erase history. Decide with the owner whether the keystore
   and password need rotation; if they do, plan the user migration before
   changing the certificate.

### Where to update

- `app/build.gradle.kts` lines 20–25: replace the literals with protected
  configuration lookups.
- Local secrets: `~/.gradle/gradle.properties` or environment variables, outside
  the repository.
- CI secrets: the protected release environment, not a pull-request workflow.
- Keystore: `app/pocket-release.jks` is the current local path; keep it backed up
  offline and out of git.

### Acceptance

- `git grep` finds no literal store/key passwords in the Gradle file.
- A release build succeeds with the protected values present.
- A release build fails clearly when they are absent.
- The signed APK's certificate matches the previously installed release
  certificate.
- No keystore or password is committed, logged, or attached to a release.

### Risks and limits

- Changing the certificate breaks in-place updates. Users would have to uninstall
  and reinstall, losing local data unless they have a backup. Do not do that as a
  casual “security cleanup.”
- Changing the password without changing the key does not change the
  certificate, but old copies of the keystore still work with the old password.
  If the keystore was exposed, treat it as a key-compromise decision, not a
  password-only edit.
- The current release process has no CI release guard for the empty update key.
  That is a separate follow-up; the four blockers here are the minimum to make
  the first real update testable.

## Ordered rollout

Use this order; later steps depend on earlier ones.

1. **Owner approval (done).** The owner approved v1.8 / versionCode 9 and
   authorized the release after all four blockers close and `main` is complete.
2. **Update key.** Generate the Ed25519 pair, store the private key offline, paste
   the raw public key into `UpdateKeys.kt`, and build/install a client with it.
3. **Signing configuration.** Move the release keystore path, alias, and
   passwords to protected local/CI configuration. Keep the same certificate.
4. **Release build.** Bump the version only after approval; build and sign the
   APK(s); record exact size, SHA-256, signer SHA-256, and public URLs.
5. **APK release.** Publish the versioned APK release and checksum. Do not rename
   already-published files.
6. **Feed release.** Sign the payload, build `stable.json`, create the
   `update-feed` prerelease, upload the feed, and verify the published URL.
7. **End-to-end test.** Install the older build, run the test matrix, confirm the
   update, data preservation, pause behavior, and failure cases.
8. **Release decision.** After the evidence is attached and `main` is complete,
   publish the authorized v1.8 release. Do not publish from a child branch.
9. **Post-release.** Keep the feed current, pause immediately if a release is
   unsafe, and plan key rotation before it is needed.

## What the owner must do versus what an agent can do

| Task | Owner | Agent, after permission |
|---|---|---|
| Generate or handle the update private key | Approve the key and back it up offline | Yes; generate outside the repo and never print or commit the private key |
| Paste the public key into `UpdateKeys.kt` | Can provide the value | Yes |
| Create the GitHub `update-feed` release | Approve the release | Yes, after explicit release permission |
| Sign the feed | Approve the publication | Yes, with the protected private key; never print it |
| Move signing credentials to local/CI secrets | Approve the storage location | Yes, code/config change |
| Bump version / tag / release | Approve the version and release | Yes, after explicit permission |
| Run unit tests and debug build | No | Yes |
| Run device E2E test | Approve the test build | Yes, with a test device and published feed |
| Push, open a PR, merge, tag, release | Authorize the actions | Yes, after explicit permission |

## Verification commands for the documentation branch

This branch changes docs only. The relevant checks are:

```bash
git diff --check
git status --short
# Check every relative Markdown link resolves.
```

When app code changes later, use the repository pipeline:

```bash
./gradlew testDebugUnitTest assembleDebug
```

The updater's current unit baseline is 104 tests, 0 failures, 0 errors. Full
device install testing remains blocked until blockers 1 and 2 are closed.

## Do not do

- Do not publish v1.8 until all four blockers close and `feat/auto-update`
  merges to `main`.
- Do not weaken the signature, hash, size, ABI, or signer checks to make a test
  pass.
- Do not commit the update private key, the release keystore, or any password.
- Do not change the release certificate without a migration plan.
- Do not use `git add .` or `git add -A`; stage explicit paths.
- Do not push, open a PR, merge, tag, or release without explicit permission.

## Related

- [Auto-update research](../development/auto-update-research.md) — why 12 hours,
  signed key versus polling, 15-day comparison, industry practice, Voxa lineage,
  and the v1.8 audit.
- [Auto-update reference](../development/auto-update.md) — feed schema and
  runtime behavior.
- [Auto-update design](../development/auto-update-design.md) — design choices and
  limitations.
- [Publish a signed update feed](update-feed.md) — full publication procedure.
- [APK naming](apk-naming.md) — names, checksums, and release checklist.
- [Install Pocket](../../INSTALL.md) — manual install and upgrade fallback.
