# SMS Organizer

Android SMS app inspired by the retired Microsoft SMS Organizer.

## Features

- **Default SMS app** - send, receive, and store messages
- **Categories** - Personal, Transactions, Offers, OTP (on-device rules, English + Persian)
- **OTP** - detect codes and one-tap copy from messages; copy directly from notifications
- **Notifications** - inline quick reply, archive/delete, and OTP copy actions
- **Spam blocking** - block a sender from a conversation; messages move to Spam and no notifications are shown
- **Archived folder** - archive conversations and restore them later
- **Full-text search** - searches every message body, address, and contact name
- **Scheduled SMS** - schedule a message from a conversation or the compose screen
- **Message reminders** - long-press a message to copy it or set a reminder
- **Dual / multi-SIM** - pick which SIM to send with; messages show which SIM they used
- **Compose helpers** - contact picker and contact suggestions while typing
- **OTP cleanup** - optional auto-delete of OTP messages after 24 hours, or clean up manually
- **Appearance** - System / Light / Dark theme
- **Other actions** - mark unread, mark all read, archive, delete, re-classify messages
- **GitHub Actions** builds debug + release APKs on every push

## Requirements

- Android 8.0+ (API 26)
- Set this app as the **default SMS app** for full send/receive
- Grant SMS, phone, contacts, and notification permissions

### Sideloaded APK / "denied default SMS app"

Android 13+ (especially 15) blocks SMS role for apps not installed from Play Store until you allow restricted settings:

1. Open **Settings → Apps → SMS Organizer**
2. Tap the **⋮** menu → **Allow restricted settings**
3. Return to the app and tap **Set as default SMS app**, or choose it under **Settings → Apps → Default apps → SMS app**

## Build locally

```bash
./gradlew assembleDebug
```

APK: `app/build/outputs/apk/debug/SMS-Organizer-<version>-debug.apk`

## CI

Workflow: [`.github/workflows/android.yml`](.github/workflows/android.yml)

- Runs on push/PR to `main` / `master`
- Uploads APK artifacts
- On tags `v*`, attaches APKs to a GitHub Release

## Privacy

Classification runs fully on-device. No cloud sync or analytics.

## Known limitations

- MMS media is not parsed/downloaded yet (receiver stub is present for the default SMS role).
