# Pocket Auto-Update Reference

Status: implemented on `feat/auto-update`; not yet in a published release.
Date: 2026-12-04.

Pocket can check a signed update feed, download a verified APK on an unmetered
network, and hand the APK to Android's installer for an explicit user
confirmation. This page is the technical reference for the implemented
updater. For the rationale, see the
[auto-update design](auto-update-design.md). For the user steps, see
[How to update Pocket in the app](../user/auto-update.md).

The updater never installs silently. It also never trusts a feed just because
it came from GitHub: the feed must carry a valid Ed25519 signature from a key
pinned in the app.

## Configuration

All updater constants live in
[`UpdateModels.kt`](../../app/src/main/java/in/pocket/pocket/update/UpdateModels.kt).

| Constant | Value | Meaning |
|---|---|---|
| `SCHEMA` | `1` | Only feed schema 1 is accepted |
| `CHANNEL` | `stable` | Only the stable channel is accepted |
| `FEED_URL` | `https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json` | Signed feed location |
| `MAX_FEED_BYTES` | 65,536 | Feed envelope size cap |
| `MAX_APK_BYTES` | 67,108,864 (64 MiB) | APK size cap |
| `CHECK_INTERVAL_HOURS` | `12` | Job period and automatic-check gate |
| `UPDATE_JOB_ID` | `7100` | `JobScheduler` job ID |

Allowed APK ABI keys are `universal`, `arm64-v8a`, `armeabi-v7a`, `x86_64`,
and `x86`. APK URLs must use HTTPS and a host that is `github.com`,
`githubusercontent.com`, or a subdomain of either. Redirects are followed only
after the new URL passes the same check.

The pinned release key is configured in
[`UpdateKeys.kt`](../../app/src/main/java/in/pocket/pocket/update/UpdateKeys.kt):

| Setting | Current value |
|---|---|
| Key ID | `pocket-update-2026-01` |
| Public key | Empty placeholder; the updater fails closed |
| Expected key format | Base64 of the raw 32-byte Ed25519 public key |

`PUBLIC_KEY_BASE64` must not be an X.509 `SubjectPublicKeyInfo` blob. Until the
release key is provisioned, every real feed fails with `Unknown update signing
key`.

## Feed envelope

The feed is a JSON envelope. The `payload` is Base64 of the exact payload
bytes, and `signature` is Base64 of the 64-byte Ed25519 signature over those
decoded bytes.

```json
{
  "keyId": "pocket-update-2026-01",
  "payload": "BASE64_OF_EXACT_PAYLOAD_BYTES",
  "signature": "BASE64_OF_64_BYTE_SIGNATURE"
}
```

Rules:

- Use standard Base64 with padding; URL-safe Base64 is not accepted.
- `keyId` must match a pinned key. Unknown key IDs are rejected.
- The signature is checked before the payload is parsed.
- The feed is capped at 64 KiB before and while reading it.
- Unknown JSON fields are rejected. A new field requires a client that
  understands it, or a new schema.
- `schema` must be `1`; `channel` must be `stable`.

## Feed payload

The payload uses camelCase field names. A non-paused feed looks like this:

```json
{
  "schema": 1,
  "channel": "stable",
  "generatedAt": "2026-12-04T12:00:00Z",
  "serial": 42,
  "paused": false,
  "message": null,
  "version": {
    "versionName": "1.8",
    "versionCode": 9,
    "minSupportedVersionCode": 0,
    "releaseNotesUrl": "https://github.com/Sanjai52/Pocket/releases/tag/v1.8"
  },
  "assets": [
    {
      "abi": "universal",
      "url": "https://github.com/Sanjai52/Pocket/releases/download/v1.8/Pocket-v1.8-universal.apk",
      "sha256": "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
      "sizeBytes": 34827660,
      "signerSha256": "abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789"
    }
  ]
}
```

The example values are placeholders. Replace the hashes, size, URL, version,
and serial with values from the published artifacts.

### Payload fields

| Field | Type | Required | Rules |
|---|---|---|---|
| `schema` | integer | yes | Must be `1` |
| `channel` | string | yes | Must be `stable` |
| `generatedAt` | string | yes | Non-blank; ISO 8601 is recommended |
| `serial` | integer | yes | Positive; must increase for a new offer |
| `paused` | boolean | no | Defaults to `false`; `true` withdraws new offers |
| `message` | string or null | no | Shown for a paused manual check |
| `version` | object | unless paused | Required when `paused` is `false` |
| `assets` | array | unless paused | At least one asset when `paused` is `false` |

### Version fields

| Field | Type | Required | Rules |
|---|---|---|---|
| `versionName` | string | yes | Non-blank display name |
| `versionCode` | integer | yes | Positive; must be greater than the installed version |
| `minSupportedVersionCode` | integer | no | `0..versionCode`; above the installed version means manual installation |
| `releaseNotesUrl` | string or null | no | HTTPS; validated but not currently shown in Settings |

### Asset fields

| Field | Type | Required | Rules |
|---|---|---|---|
| `abi` | string | yes | One of the five allowed ABI keys; unique per feed |
| `url` | string | yes | HTTPS GitHub/GitHubusercontent URL |
| `sha256` | string | yes | 64 hex characters; compared case-insensitively |
| `sizeBytes` | integer | yes | `1..67108864`; exact downloaded byte count |
| `signerSha256` | string | yes | 64 hex characters; SHA-256 of the APK signing certificate |

A per-ABI feed should still include `universal` so a device with an unlisted
ABI is not stranded. The current safety cap is the same 64 MiB for every asset;
there is no separate per-ABI cap.

## Check pipeline

`UpdateChecker` performs three stages:

1. Fetch the feed with `HttpUpdateFeedSource`.
2. Verify the envelope and payload with `UpdateFeedVerifier`.
3. Evaluate version, serial, ABI, and signer policy with `UpdatePolicy`.

`UpdatePolicy` evaluates in this order:

1. `paused` returns `Paused`; it bypasses serial and version checks.
2. `serial <= lastSerial` returns `Rejected` (replay or stale feed).
3. `versionCode <= installedVersionCode` returns `UpToDate`.
4. `minSupportedVersionCode > installedVersionCode` returns `Rejected` with a
   manual-installation message.
5. The first matching ABI in `Build.SUPPORTED_ABIS` wins; `universal` is the
   fallback. No match returns `Rejected`.
6. The asset `signerSha256` must match the installed app's first signing
   certificate; a mismatch returns `Rejected`.
7. A valid result is `Available`.

The installed signer is the SHA-256 of the first signing certificate returned
by `PackageManager` (`GET_SIGNING_CERTIFICATES` on API 28+,
`GET_SIGNATURES` on API 26-27). Multi-signer APKs are not handled specially.

## Persistence and gating

`UpdateRepository.check()` runs on `Dispatchers.IO`. `UpdateCheckGate` decides
whether an automatic check is allowed:

| Situation | Result |
|---|---|
| `force = true` | Run immediately, even when automatic updates are off |
| Automatic updates off | Skip |
| No previous check | Run |
| Less than 12 hours since the last check | Skip |
| 12 hours or more | Run |

Persistence behavior:

| Result | Last check | Last serial |
|---|---|---|
| `UpToDate` | Now | Feed serial |
| `Paused` | Now | Feed serial |
| `Available` | `0` | Not committed until the APK is staged |
| `Rejected` | Now | Unchanged |
| `Failed` | Unchanged | Unchanged |
| `Skipped` | Unchanged | Unchanged |

The `Available` row is deliberate: a metered-network check can be retried when
Wi-Fi becomes available. The download service commits the serial only after a
successful download and staging operation.

`PocketPrefs` stores the toggle and update state in the existing
`pocket_prefs` DataStore:

| Preference | Default |
|---|---|
| `auto_update_enabled` | `true` |
| `update_last_check_at` | `0` |
| `update_last_serial` | `0` |
| Staged version code, name, path, hash, signer, and feed serial | Absent |

## Runtime flow

### App startup

`PocketApplication.onCreate()` creates the notification channel and calls
`UpdateScheduler.sync()`. The scheduler reads the toggle on
`Dispatchers.IO` and schedules or cancels job `7100`.

### Periodic job

`UpdateScheduler` creates a persisted periodic job:

- network type: `NETWORK_TYPE_ANY`;
- period: 12 hours;
- persisted across reboot by `JobScheduler`;
- no update-specific boot receiver.

`UpdateJobService` runs the check on `Dispatchers.IO`. If an update is
available:

- an already-staged APK at the same or newer version produces a ready
  notification;
- an unmetered network starts the foreground download service;
- a metered network posts an available notification instead.

A failed periodic check is silent and is retried by the next job. The job
always calls `jobFinished`.

### Download

`UpdateDownloadService` is a foreground service with the `dataSync` type. It
downloads to `filesDir/updates/Pocket-<versionCode>.apk`.

`UpdateDownloader`:

- rejects a declared size above 64 MiB;
- writes to a `.part` file;
- fails if the stream exceeds the feed's `sizeBytes` or the 64 MiB cap;
- verifies the exact byte count;
- verifies SHA-256;
- deletes the partial and destination files on failure;
- renames the verified part file into place.

The service then stores `StagedUpdate` in DataStore, commits the feed serial,
and posts a ready notification. There is no resume: an interrupted download
restarts from zero on the next attempt.

### Install

The Settings install action:

1. Checks `PackageManager.canRequestPackageInstalls()`.
2. Sends the user to the system unknown-apps screen if permission is missing.
3. Opens a `PackageInstaller` session with `MODE_FULL_INSTALL`.
4. Copies the staged APK into the session.
5. Commits with a mutable `PendingIntent` to `InstallResultReceiver`.

Android shows its installer confirmation. On success, the receiver clears the
staged DataStore entry and posts a "Pocket updated" notification. On failure,
it posts an installation-failure notification.

The client does not re-parse the staged APK before opening the installer. It
relies on the signed feed and Android's installer for package, signature, and
version compatibility. There is no silent-install, accessibility-automation,
root, or device-owner path.

## Settings behavior

The Settings screen exposes:

- **Automatic updates** — default on. Turning it on requests notification
  permission on Android 13+. Turning it off cancels the periodic job.
- **Check for updates** — a manual check with `force = true`, so it works even
  when automatic updates are off.
- **Status** — up to date, checking result, paused message, update available,
  or staged version.
- **Install Pocket X** — appears when an APK is staged.
- **Unknown apps** — opens the system permission screen when needed.

Current toggle behavior is narrower than "cancel everything": turning the
toggle off cancels future scheduled checks, but an already-running download can
finish and an already-staged APK is not deleted. A paused feed likewise
withdraws new offers but does not delete a staged APK.

## Security properties

- The feed is signed with Ed25519 and verified with Tink `1.24.0`.
- The feed is fetched only over HTTPS from GitHub/GitHubusercontent hosts.
- Every redirect is revalidated against the HTTPS and host rules.
- The feed size, asset size, hash, and signature are bounded and checked.
- The feed serial prevents replay; `versionCode` prevents downgrade offers.
- The asset signer must match the installed app signer.
- APK downloads happen in a foreground service and only on an unmetered
  network.
- Installation always goes through Android's installer and user confirmation.

## Known limitations

These are current implementation boundaries, not future promises:

- Only one pinned update key exists. There is no feed-driven key rotation or
  revocation list; rotating the key requires shipping a new app version that
  trusts the new key.
- `UpdateKeys.PUBLIC_KEY_BASE64` is empty in this branch, so a real feed fails
  closed until the release key is provisioned.
- The `update-feed` release and `stable.json` asset do not exist yet. A manual
  check currently reaches GitHub and fails with HTTP 404.
- There is no metered-network download override. A manual check on a metered
  network tells the user to connect to Wi-Fi.
- There is no download resume, retry backoff, or per-ABI size cap.
- Turning automatic updates off does not cancel an in-flight download or clear
  a staged APK.
- A paused feed does not delete a staged APK.
- A staged APK is not revalidated against a fresh feed immediately before the
  installer opens.
- A stale staged entry is not reconciled automatically if the app was updated
  outside the updater.
- Notification permission is requested when the toggle is turned on. Because
  the toggle defaults on, a fresh install may stage an update without a
  notification until the user toggles it or grants the permission.
- Full download-to-install end-to-end testing is blocked until the feed release
  and release key exist.

## Tests and verification

Update-specific unit tests cover:

- signed-envelope parsing, Ed25519 verification, unknown keys, tampered
  payloads, malformed Base64, schema rejection, HTTPS/host rejection, hash
  format, and the 64 MiB cap;
- ABI preference, universal fallback, no-compatible-asset rejection, serial
  replay, equal/older versions, paused feeds, and signer mismatch;
- download hash and size rejection with partial-file cleanup;
- automatic/manual check gating.

Run the full suite and debug build:

```bash
./gradlew testDebugUnitTest assembleDebug
```

The verified baseline on this branch is **104 tests, 0 failures, 0 errors**.
Device verification covered a fresh install, Settings toggle and status,
manual check failure handling, job `7100` registration, notification channel
`pocket_updates`, and a frame check that froze at 54 frames with 0 slow UI
frames.

## Related

- [Auto-update design](auto-update-design.md) — why the updater is split into
  check, download, and install stages.
- [How to update Pocket in the app](../user/auto-update.md) — user-facing steps.
- [How to publish a signed update feed](../releases/update-feed.md) — release
  key, payload, signing, and publication.
- [APK naming](../releases/apk-naming.md) — artifact names and release
  checklist.
