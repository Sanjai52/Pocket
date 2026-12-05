# Why Pocket Uses a Signed Update Feed

Status: implemented on `feat/auto-update`; release key and feed publication
are still pending.
Date: 2026-12-04.

Pocket is distributed as a sideloaded APK from GitHub releases. Without an
updater, every release depends on the user noticing a new tag, choosing the
right APK, downloading it, and installing it over the current app. That is
friction, but the harder problem is trust: an APK downloaded from a release
page is not automatically the APK Pocket's release key signed.

The updater exists to make the common path shorter without making the trust
boundary invisible. The user still confirms the install in Android's installer;
Pocket only prepares and verifies the bytes.

For the field-by-field contract, see the
[auto-update reference](auto-update.md). This page explains the design choices
behind it.

## The problem

There are four separate questions an update path must answer:

1. **Is this feed really from Pocket?** HTTPS protects the transport, but it
   does not protect a compromised GitHub release, a mistaken upload, or a
   redirect to another host.
2. **Is this APK the APK the feed described?** A feed that lists a URL is not
   enough; the bytes must match an exact size and SHA-256.
3. **Will this APK install over the current app?** It must have a higher
   `versionCode` and the same signing certificate as the installed app.
4. **Did the user choose to install it?** Android's installer is the final
   boundary; an updater must not bypass it.

A plain JSON file fetched over HTTPS answers none of the first three
questions. A signed envelope answers the first; the hash and size answer the
second; the installed signer and version policy answer the third. The
`PackageInstaller` flow answers the fourth.

## The approach

### 1. The feed is the trust root

The app pins one Ed25519 public key. The feed envelope contains a key ID, the
Base64 payload, and the signature over the decoded payload bytes. The signature
is checked before the payload is parsed. A feed from an unknown key, a
malformed envelope, an unsupported schema, or a tampered payload is rejected.

The feed is not trusted because it is hosted on GitHub. GitHub is a transport
and storage layer; the pinned key is the authority.

The current release supports one key ID. Key rotation is an app-release
operation: ship a client that trusts the new key, then publish feeds signed by
it. The earlier draft explored a feed-driven K1/K2 recovery scheme, but that is
not part of this implementation.

### 2. The feed describes exact bytes

Each asset has an ABI, an HTTPS URL, a SHA-256, an exact byte size, and the
expected APK signer SHA-256. The client selects the first ABI in
`Build.SUPPORTED_ABIS`, falls back to `universal`, and rejects the offer if the
selected asset's signer does not match the installed app.

The download is written to a `.part` file and only renamed into place after the
length and hash match. A failed download deletes the partial file. The 64 MiB
cap is a safety bound, not a prediction of future APK size.

### 3. Check, download, and install are separate stages

Keeping the stages separate makes failure behavior predictable:

- A **check** can run on any network. It only reads a small signed JSON file.
- A **download** can be large and is restricted to an unmetered network. It
  runs in a foreground service so the transfer can outlive a job.
- An **install** is always a user action and always goes through Android's
  installer.

This is why the periodic job does not download on a metered connection, and why
a manual check on a metered connection reports "Connect to Wi-Fi" instead of
starting a transfer.

### 4. The job is a scheduler, not the updater

`JobScheduler` runs a persisted check every 12 hours with a network constraint.
The same 12-hour interval is used by the check gate. The job does not hold a
long-lived process, and the updater has no boot receiver; `JobScheduler`
persists the job across reboot.

The download is a foreground service because a ~35 MB APK can outlive a job's
execution window. The service owns the transfer, the hash check, and the
staged-state write.

### 5. The installer is the final boundary

Pocket uses `PackageInstaller` with an explicit user action. It does not use
accessibility automation, root, device-owner provisioning, or a silent install
path. If the user has not allowed unknown apps, Settings sends them to the
system permission screen.

The app checks the feed's signer against the installed signer before
downloading. Android's installer remains responsible for package, signature,
and version compatibility at install time. The current client does not re-parse
the staged APK immediately before opening the installer.

## Trust boundaries

```text
GitHub release / feed host
        │  HTTPS, host allowlist, redirect validation
        ▼
Signed envelope ── Ed25519 verification against pinned key
        │
        ▼
Payload JSON ── strict schema, serial, version, ABI, signer policy
        │
        ▼
APK download ── exact size + SHA-256 + 64 MiB cap
        │
        ▼
Staged file ── PackageInstaller session
        │
        ▼
Android installer ── user confirmation
        │
        ▼
Installed app
```

The user is inside the boundary at the final step, not outside it. Pocket can
prepare an update; it cannot install one without the system prompt.

## Trade-offs

| Decision | Cost | Why it is acceptable |
|---|---|---|
| Signed feed instead of trusting GitHub | Key management and a release step | A compromised release page or mistaken upload does not become an install |
| 12-hour job and gate | A release can take up to a day to be noticed | Avoids waking the network on every app start |
| Wi-Fi-only downloads | Metered users wait | A ~35 MB APK is large enough to matter; no metered override is implemented yet |
| Foreground service | A visible download notification | The transfer survives the job and reports progress/failure |
| 64 MiB cap | A future APK could exceed it | The current universal APK is about 35 MB; the cap leaves room without allowing unbounded storage |
| One pinned key | Rotation needs an app release | Simpler trust model than a feed-driven recovery protocol |
| No resume | Interrupted downloads restart | Keeps the staging and verification path simple |
| No silent install | The user must confirm | Matches Android's security model and Pocket's data-safety posture |
| Universal fallback | Larger download on unusual ABIs | Prevents a device with an unlisted ABI from being stranded |

## Alternatives considered

### Play Store / Play Core in-app updates

Not applicable while Pocket is distributed through GitHub releases. Adding Play
distribution would change the release and signing model, not just the updater.

### A JSON feed over HTTPS without a signature

Rejected. HTTPS does not authenticate a release asset after publication, and a
mistaken or malicious release upload would be enough to offer an APK.

### A custom update server with server-side targeting

Rejected for the first release. A signed static feed on GitHub is simpler,
auditable, and works with the existing release channel. A server would add
availability, privacy, and operations work without improving the core trust
check.

### WorkManager instead of JobScheduler

Rejected to avoid a new scheduling dependency for one periodic job.
`JobScheduler` is sufficient, persisted, and already available at API 26.

### BouncyCastle instead of Tink

Tink's verify-only Ed25519 path is small and is covered by unit tests against
generated keys. BouncyCastle would add a larger dependency for the same
operation.

### Silent install / device owner

Rejected. Pocket is a personal finance app, not a managed-device app. Silent
install would be a security and trust regression.

### Feed-driven key rotation

Deferred. The current app trusts one pinned key. A recovery-key protocol needs
a carefully tested state machine and a client release; it is not part of this
implementation.

## Current release blockers

The design is implemented, but a real end-to-end update is not yet possible:

- `UpdateKeys.PUBLIC_KEY_BASE64` is empty, so verification fails closed.
- The `update-feed` release and `stable.json` asset are not published; the
  manual check currently gets HTTP 404.
- Release signing in `app/build.gradle.kts` still contains hardcoded
  store/key passwords. That is a release-process blocker and should be moved
  to protected environment configuration before shipping.
- A version bump requires explicit owner approval.

These are release blockers, not reasons to weaken the feed checks.

## Related

- [Auto-update reference](auto-update.md) — exact fields, constants, runtime
  flow, and limitations.
- [How to update Pocket in the app](../user/auto-update.md) — user steps.
- [How to publish a signed update feed](../releases/update-feed.md) — key
  generation, signing, publication, and verification.
