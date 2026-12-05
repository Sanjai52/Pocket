# How to Update Pocket in the App

This guide shows how to check for, download, and install a Pocket update from
inside the app. The update still opens Android's installer; Pocket never
installs anything silently.

> **Availability:** v1.8 and later include the updater. The official v1.7 and
> earlier releases do not, so install v1.8 manually once from the release page
> using the steps in [Install Pocket](../../INSTALL.md).

## Before you start

- Pocket must be installed from an official release signed with the same
  release certificate. A debug build cannot be updated by an official APK.
- A network connection is required for the check. The APK download waits for
  Wi-Fi or another unmetered connection.
- Android 13 and later may ask for notification permission. Pocket uses
  notifications to tell you when an update is ready.
- Android may ask you to allow Pocket to install unknown apps. This is the same
  permission used for a manual APK install.

## Turn on automatic updates

1. Open **Settings**.
2. Find the **Updates** section.
3. Turn on **Automatic updates**.

Pocket checks about every 12 hours when the app is running or scheduled by
Android. It only downloads an APK on Wi-Fi or another unmetered network. If the
phone is on mobile data, Pocket shows that an update is available and waits for
Wi-Fi.

On Android 13 and later, turning the switch on asks for notification
permission. If you deny it, the update can still be staged and installed from
Settings, but Pocket cannot show the ready notification.

## Check for an update now

1. Open **Settings**.
2. Tap **Check for updates**.
3. Read the status under the row.

Possible results:

| Status | What it means |
|---|---|
| `Pocket is up to date` | The installed version is current |
| `Update available. Connect to Wi-Fi to download.` | An update exists, but the phone is metered |
| `Downloading Pocket X…` | The foreground download started |
| `Pocket X is ready to install` | The APK is downloaded and verified |
| `Updates are paused` | The publisher withdrew new offers |
| `Could not check for updates. Try again later.` | The feed is missing, unreachable, or could not be verified |

A manual check works even when **Automatic updates** is off. It still verifies
the signature, size, hash, version, ABI, and signer.

## Install a downloaded update

When a verified APK is ready, Pocket shows a notification and an **Install
Pocket X** button in Settings.

1. Tap **Install Pocket X**.
2. If Android says Pocket cannot install unknown apps, tap the prompt and allow
   **Pocket** in **Settings → Apps → Special access → Install unknown apps**.
3. Return to Pocket. Pocket tries to open the installer again; if it does not,
   tap **Install Pocket X** once more.
4. Confirm the install in Android's installer.

Pocket's data is preserved during a normal update. Do not uninstall the app
first unless you have a backup and accept losing local data.

## Turn automatic updates off

Turn off **Automatic updates** in Settings. This cancels future scheduled
checks. It does not cancel a download that is already running, and it does not
delete an APK that is already staged; you can still install a staged update or
ignore it.

## Troubleshooting

| Symptom | What to do |
|---|---|
| `Could not check for updates. Try again later.` | Check the connection and try again later. The published feed may not exist yet, or the app's pinned update key may not match the feed |
| `Update available. Connect to Wi-Fi to download.` | Connect to Wi-Fi or another unmetered network. There is no metered-download override in this version |
| No notification appears | Allow notifications for Pocket in Android settings, or open Settings and check the update row |
| `Allow Pocket to install unknown apps` | Open the unknown-apps setting from the prompt, allow Pocket, then return to Pocket; if the installer does not open, tap Install again |
| `Update download failed` | Check free storage and the connection, then tap **Check for updates** again |
| `This update requires a manual installation` | The release no longer supports automatic updates from your version. Install the APK manually from the release page |
| `Update feed serial is not newer` | Pocket already processed a newer feed. Wait for the next signed feed or check the release page |
| Installer says the app is incompatible | The installed build and the APK use different signing keys. Install the official release build or uninstall the old build after backing up |

## Privacy and network use

Pocket contacts the feed URL in
[`UpdateConfig.FEED_URL`](../../app/src/main/java/in/pocket/pocket/update/UpdateModels.kt)
when it checks for updates. The feed is a small JSON document. The APK is
downloaded only after the feed is verified. Pocket does not send transaction
data, account data, or a user identifier as part of the update check.

The technical details, including the signed feed format and failure behavior,
are in the [auto-update reference](../development/auto-update.md).

## Manual install fallback

If the in-app path is unavailable, download the APK from the release page and
follow [Install Pocket](../../INSTALL.md). Manual installs use the same APK
bytes and signing certificate; the in-app updater is a convenience, not a
separate distribution channel.
