# Install Pocket

Pocket is an Android app. Install an official APK from the
[latest GitHub release](https://github.com/Sanjai52/Pocket/releases/latest), or
build it from source.

## Which file do I need?

| File | Use it when |
|---|---|
| `Pocket-v1.8-universal.apk` | Most people. Contains `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64`; works on phones and the emulator. |
| `Pocket-v1.8-arm64-v8a.apk` | Modern 64-bit ARM phones, when an ABI-specific build is published. |
| `Pocket-v1.8-armeabi-v7a.apk` | Older 32-bit ARM phones, when an ABI-specific build is published. |
| `Pocket-v1.8.0-test-<slug>.apk` | A named test build. Not a daily-use build. |

v1.8 is the current release and the first build to use the convention above.
The v1.7 release keeps its historical name, `Pocket-v1.7-release.apk`; existing
releases keep their original file names. The naming rules are in
[`docs/releases/apk-naming.md`](docs/releases/apk-naming.md).

The current v1.8 universal APK is 35,974,862 bytes. Its SHA-256 is:

```text
2e6037df493ae18f3bc02a3c2a988835698bf3999813a68f1fe7f8e230ffd533
```

If you are unsure, choose the universal APK.

## Install the official APK

1. Download the APK on the phone, or copy it to the phone.
2. Open the file in Files/Downloads.
3. If Android asks, allow the browser or file manager to install unknown apps.
   The setting is usually **Settings → Apps → Special access → Install unknown
   apps**.
4. Tap **Install**, then **Open**.

Android may show a Play Protect warning for an app installed outside Play.
Pocket is distributed through GitHub releases, not the Play Store.

## Verify the download

Release notes include the SHA-256 of the APK. Compare it before installing.

Windows:

```powershell
certutil -hashfile Pocket-v1.8-universal.apk SHA256
```

macOS:

```bash
shasum -a 256 Pocket-v1.8-universal.apk
```

Linux:

```bash
sha256sum Pocket-v1.8-universal.apk
```

The value is case-insensitive. If it does not match the release notes, download
the APK again and do not install it.

## Upgrade or clean install

An upgrade keeps Pocket's data:

```bash
adb install -r Pocket-v1.8-universal.apk
```

A clean install removes the app and its data:

```bash
adb uninstall in.marxen.pocket
adb install Pocket-v1.8-universal.apk
```

Back up first from **Settings → Backup** before uninstalling. A clean install
cannot restore data unless you have a backup.

Do not mix debug and release builds. They are signed with different keys, so
Android rejects one over the other with a signature error. Uninstall the old
build first only if you accept losing its data.

## Update from inside Pocket

v1.8 and later can check **Settings → Updates**. Pocket checks a signed feed,
downloads only on Wi-Fi or another unmetered network, and opens Android's
installer for confirmation. It never installs silently.

See [How to update Pocket in the app](docs/user/auto-update.md) for the steps,
permissions, and troubleshooting. Manual APK upgrades remain the fallback for
v1.7 and earlier, which do not contain the updater.

## Build from source

Prerequisites: JDK 17, Android SDK with API 36, and a device or emulator.

```bash
./gradlew assembleDebug
./gradlew installDebug
```

The debug APK is at `app/build/outputs/apk/debug/app-debug.apk`. Release builds
need the signing configuration described in the [README](README.md#release).

## Troubleshooting

| Symptom | What to do |
|---|---|
| `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | The installed app has a different signing key. Install the official release build, or uninstall the old build (data loss). |
| `INSTALL_FAILED_INSUFFICIENT_STORAGE` | Free space on the phone; the universal APK is about 36 MB. |
| “App not installed” | Try the universal APK. Check that the download is complete and the SHA-256 matches. |
| “App not installed” after a downgrade | Android blocks older versions. Install the newer build, or uninstall the current app first. |
| QR scanning or camera fails | Check the camera permission in Android settings; the bundled scanner works offline. |

Release notes and known limitations are in
[`docs/releases/`](docs/releases/). For the full feature list, see the
[README](README.md).
