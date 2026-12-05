# APK naming

Use one name pattern for new Pocket APKs. Do not rename files that have already
been published; old release links must keep working.

## Official releases

| Build | File name |
|---|---|
| Universal | `Pocket-v1.8-universal.apk` |
| ARM 64-bit | `Pocket-v1.8-arm64-v8a.apk` |
| ARM 32-bit | `Pocket-v1.8-armeabi-v7a.apk` |
| Prerelease | `Pocket-v1.8.0-beta.1-universal.apk` |
| Test build | `Pocket-v1.8.0-test-<short-slug>.apk` |

v1.8 is the first release to use the convention above. The v1.7 release is
`Pocket-v1.7-release.apk`; that name is historical and stays unchanged.

## Rules

- Start with `Pocket-`, then a lowercase `v`, then the version.
- Use the `versionName` from `app/build.gradle.kts`; keep `versionCode` as the
  internal integer. A file name must not disagree with the build.
- Use Semantic Versioning in the file name: `v1.8`, `v1.8.1`,
  `v1.9.0-beta.1`.
- Add `-universal` when the APK contains every ABI. Add the Android ABI name
  when the build is split: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`.
- Test builds add `-test-` and a short purpose slug, for example
  `Pocket-v1.8.0-test-upi-return.apk`.
- Do not use `-release`, `-final`, `-latest`, uppercase `V`, spaces, or a date
  in the APK name. The GitHub release tag and release notes carry that context.
- Put the SHA-256 next to the artifact, for example
  `Pocket-v1.8-universal.apk.sha256`, and repeat it in the release notes.
- Attach the repository's `LICENSE` and `NOTICE` files to the release, or
  include them in the distributed package. Recipients need the license and the
  attribution notices.
- APKs and AABs are build artifacts: they stay out of git. `/releases/` and
  `*.apk` are gitignored; publish the files through GitHub releases.
- The signed in-app update feed must use the same published APK bytes, exact
  size, SHA-256, and signer. See
  [`update-feed.md`](update-feed.md) before publishing the feed.

## Choosing the file

- **Universal** is the default. It is larger because it carries all four ABIs,
  but it works on phones and emulators.
- **`arm64-v8a`** is the right split for most modern phones.
- **`armeabi-v7a`** is for older 32-bit ARM phones.
- **`x86` / `x86_64`** are mainly for emulators and rare Intel devices.

The v1.8 universal APK is 35,974,862 bytes (~36.0 MB) because it bundles the
ML Kit barcode scanner. See
[`../development/apk-size-and-abi-findings.md`](../development/apk-size-and-abi-findings.md) for the
ABI and size evidence.

## Release checklist

1. Bump `versionCode` and `versionName`.
2. Build and test the release APK.
3. Name it with the convention above.
4. Generate the SHA-256 file.
5. Update `docs/releases/vX.Y.md` with the file name, version, size, SHA-256,
   and known limitations.
6. Attach the APK, checksum, `LICENSE`, and `NOTICE` to the GitHub release.
7. Install the release build over the previous version and confirm data is
   preserved.
8. Publish the signed update feed from the same published bytes; see
   [`update-feed.md`](update-feed.md).

For download, upgrade, and troubleshooting steps, see
[`../../INSTALL.md`](../../INSTALL.md).
