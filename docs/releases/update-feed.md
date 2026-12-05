# How to Publish a Signed Pocket Update Feed

This guide shows how to publish the signed `stable.json` feed that Pocket reads
from:

```text
https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
```

The feed is separate from the normal APK release. APKs live on a versioned
release; the signed feed lives on the `update-feed` prerelease. The feed must
point at the published APK bytes, not at local build output.

For the field-level contract, see the
[auto-update reference](../development/auto-update.md). For APK names, see
[APK naming](apk-naming.md).

## Prerequisites

- A signed release APK, or a set of signed per-ABI APKs, built from the
  release commit.
- The release certificate must be the same certificate that signed the
  currently installed app. A new certificate makes in-place updates impossible.
- OpenSSL 3.x with Ed25519 support, `base64`, `sha256sum`, and the Android
  build-tools `apksigner`.
- The Ed25519 update private key, stored outside the repository.
- Owner approval for the version bump and release.
- A GitHub release named `update-feed`, marked as a prerelease.

Do not put the private key, keystore, passwords, or signed APK in git.

## 1. Generate the update key once

Run this outside the repository, in a protected directory:

```bash
openssl genpkey -algorithm ED25519 -out update-signing-private.pem
chmod 600 update-signing-private.pem
openssl pkey -in update-signing-private.pem -pubout -out update-signing-public.pem
```

Back up the private key offline. If it is lost, existing clients cannot trust
new feeds; if it leaks, an attacker can sign a malicious feed and must be
handled as a key-compromise incident.

Derive the **raw 32-byte** public key for `UpdateKeys.PUBLIC_KEY_BASE64`:

```bash
openssl pkey -in update-signing-private.pem \
  -pubout -outform DER | tail -c 32 | base64 | tr -d '\n'
```

The result is the Base64 value, not an X.509 `SubjectPublicKeyInfo` blob. Put it
in `UpdateKeys.kt` with the matching key ID:

```kotlin
object UpdateKeys {
    const val KEY_ID = "pocket-update-2026-01"
    private const val PUBLIC_KEY_BASE64 = "<raw-32-byte-base64>"
}
```

The app currently pins one key. There is no feed-driven key rotation. To rotate
the key, first ship a client that trusts the new key, then publish feeds signed
by it. Keep the old key available for clients that have not updated yet.

Build and install that client before publishing a feed with the new key. The
current placeholder is empty, so the app fails closed until this step is done.

## 2. Publish the APK release

Build and sign the APK with the existing release certificate. Publish the APK
and its SHA-256 on a normal versioned GitHub release:

```text
Pocket-v1.8-universal.apk
Pocket-v1.8-universal.apk.sha256
```

Use the names and checksum rules in [APK naming](apk-naming.md). Record:

- the exact APK byte size;
- the SHA-256;
- the signing certificate SHA-256;
- the public asset URL.

Useful commands:

```bash
sha256sum Pocket-v1.8-universal.apk
wc -c < Pocket-v1.8-universal.apk
apksigner verify --print-certs Pocket-v1.8-universal.apk
```

The `Signer #1 certificate SHA-256 digest` printed by `apksigner` is the value
Pocket compares with the installed app signer. Do not use the APK file hash for
`signerSha256`.

## 3. Create the payload

Create `payload.json` with the exact bytes that will be signed. Keep it outside
the repository or in a temporary directory that is not committed.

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
      "sha256": "<64-lowercase-or-uppercase-hex>",
      "sizeBytes": 35974862,
      "signerSha256": "<64-hex-certificate-digest>"
    }
  ]
}
```

Replace the example values. In particular:

- `serial` must be greater than the last serial committed by the app. The app
  rejects `serial <= lastSerial`.
- `versionCode` must be greater than the installed `versionCode`.
- `sizeBytes` must be the exact published APK size.
- `sha256` must be the SHA-256 of the published APK bytes.
- `signerSha256` must match the certificate that signed the installed app.
- `assets` may contain per-ABI entries, but keep `universal` as a fallback.
- `minSupportedVersionCode` above the installed version makes the offer a
  manual-install requirement.
- Unknown fields are rejected by the current client. Do not add fields without
  a client update.

For a paused feed, `version` and `assets` may be omitted:

```json
{
  "schema": 1,
  "channel": "stable",
  "generatedAt": "2026-12-04T12:00:00Z",
  "serial": 43,
  "paused": true,
  "message": "Updates are paused while a release issue is investigated."
}
```

A paused feed is an emergency withdrawal. It does not delete an APK that is
already staged on a device, so publish the pause message and communicate the
limitation if a staged build is dangerous.

## 4. Sign the exact payload

Use OpenSSL 3.x. The signature is over the exact bytes of `payload.json`:

```bash
openssl pkeyutl -sign \
  -inkey update-signing-private.pem \
  -rawin \
  -in payload.json \
  -out payload.sig
```

Verify the signature before publishing:

```bash
openssl pkeyutl -verify \
  -pubin \
  -inkey update-signing-public.pem \
  -rawin \
  -in payload.json \
  -sigfile payload.sig
```

Expected output:

```text
Signature Verified Successfully
```

Do not reformat `payload.json` after signing. If you change one byte, sign it
again.

## 5. Build the envelope

The app expects standard Base64 with padding for both fields:

```bash
PAYLOAD=$(base64 < payload.json | tr -d '\n')
SIGNATURE=$(base64 < payload.sig | tr -d '\n')

cat > stable.json <<EOF
{
  "keyId": "pocket-update-2026-01",
  "payload": "$PAYLOAD",
  "signature": "$SIGNATURE"
}
EOF
```

`keyId` must match `UpdateKeys.KEY_ID`. The `signature` must decode to 64
bytes; the public key must decode to 32 bytes.

Check the envelope before upload:

```bash
python - <<'PY'
import base64, json
from pathlib import Path

envelope = json.loads(Path("stable.json").read_text())
payload = base64.b64decode(envelope["payload"])
signature = base64.b64decode(envelope["signature"])
print("payload bytes:", len(payload))
print("signature bytes:", len(signature))
print(payload.decode())
PY
```

The decoded payload must match `payload.json` byte for byte.

## 6. Publish the feed

Create or update the `update-feed` GitHub release and upload `stable.json` as an
asset. Mark it as a **prerelease** so it does not become the repository's
"latest" release.

The app reads:

```text
https://github.com/Sanjai52/Pocket/releases/download/update-feed/stable.json
```

Do not rename the asset or move the feed to a versioned release without a
client update: the URL is compiled into `UpdateConfig.FEED_URL`.

The feed is small; it is capped at 64 KiB by the client. The APK assets remain
on the normal release and must be reachable through the URLs in the payload.

## 7. Verify the published feed

Run these checks against the **published** files, not local build output:

1. Download `stable.json` from the feed URL.
2. Decode `payload` and compare it with the signed `payload.json`.
3. Verify the Ed25519 signature with `update-signing-public.pem`.
4. Download each APK URL and compare `sha256sum` and `wc -c` with the feed.
5. Compare `apksigner verify --print-certs` with `signerSha256`.
6. Install an older signed build and use **Settings → Check for updates**.
7. Confirm the update is offered, downloaded on Wi-Fi, and passed to Android's
   installer.
8. Publish a paused feed with a higher serial and confirm the manual status
   shows the pause message.
9. Publish a resumed feed with an even higher serial and confirm the offer
   returns.

The full download-to-install path cannot be validated until the release key and
`update-feed` release exist.

## 8. Pause, resume, and roll back

- **Pause:** publish `paused: true` with a higher serial and a clear `message`.
- **Resume:** publish a non-paused feed with a serial higher than the paused
  feed.
- **Roll back:** Android does not install a lower `versionCode`. Publish a new
  higher version with the fix; do not try to make clients downgrade.
- **Key compromise:** ship a client that trusts a new key, then rotate the
  feed. The current release has no feed-driven revocation list.

## Release checklist

- [ ] Version bump approved; `versionCode` and `versionName` updated.
- [ ] Release APK(s) built and signed with the existing certificate.
- [ ] APK bytes, SHA-256, exact size, and signer SHA-256 recorded.
- [ ] `UpdateKeys.PUBLIC_KEY_BASE64` provisioned with the raw 32-byte key.
- [ ] `payload.json` has a higher serial and the correct version/ABI data.
- [ ] `payload.json` signed; `openssl pkeyutl -verify` succeeds.
- [ ] `stable.json` has matching `keyId`, standard Base64 payload, and 64-byte
  signature.
- [ ] `update-feed` is a prerelease and `stable.json` is uploaded.
- [ ] Published APK URLs, hashes, sizes, and signer all rechecked.
- [ ] Old-build → new-build update tested on a device.
- [ ] Paused-feed behavior tested.
- [ ] No private key, keystore, password, or APK committed to git.

## Troubleshooting

| Symptom | Likely cause |
|---|---|
| HTTP 404 on check | `update-feed` release or `stable.json` asset is missing |
| `Unknown update signing key` | `keyId` does not match `UpdateKeys.KEY_ID`, or the public key is empty |
| `Update feed signature verification failed` | Payload bytes changed after signing, wrong key, or wrong Base64 |
| `Update feed serial is not newer` | Reused or lower serial |
| `No compatible APK for this device` | No matching ABI and no `universal` fallback |
| `APK signer does not match the installed app` | APK was signed with a different certificate |
| `Downloaded file size does not match` | `sizeBytes` is not the published byte count |
| `Downloaded APK hash does not match` | `sha256` is not the published APK hash, or the upload changed |
| `This update requires a manual installation` | `minSupportedVersionCode` is above the installed version |

## Related

- [Auto-update reference](../development/auto-update.md) — feed schema,
  policy, and runtime behavior.
- [Auto-update design](../development/auto-update-design.md) — why the feed is
  signed and why installation stays explicit.
- [How to update Pocket in the app](../user/auto-update.md) — user steps.
- [APK naming](apk-naming.md) — release artifact names and checksums.
- [Install Pocket](../../INSTALL.md) — manual APK installation and fallback.
