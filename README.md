# We Chat

An unofficial WhatsApp client for Android that runs the whole protocol on the phone.
No server, no companion process, no paid service: the app links to your WhatsApp account
as a companion device (the same way WhatsApp Web does) and talks to WhatsApp directly.

Package `com.subaruflugle.wchat`, built for **armeabi-v7a** only.

## How it works

```
app/                     Kotlin + Views UI (pairing, chats, chat, settings)
wabridge/                Go engine (whatsmeow) exposed as an AAR through gomobile
.github/workflows/       builds the AAR for android/arm, then the APK
keystore/wchat.jks       release key (see Signing)
```

The Go side exposes a deliberately small surface of plain strings: pair, poll events,
send text/image/audio, mark read, logout. Everything crossing into Kotlin is JSON, so
upgrading whatsmeow does not break the UI.

## What works in this build

- Pairing with a QR code, or with the 8 character phone-number code
- Chat list, chats from WhatsApp's history sync, live messages in both directions
- Text, photos, voice notes (OGG/Opus as a real voice note on Android 10+, AAC below that)
- Foreground service so messages arrive while the app is in the background
- Arabic RTL UI, dark theme with the red accent, launcher icon

## What it cannot do

- **Calls.** whatsmeow does not implement voice or video calls.
- **Push notifications.** There is no push channel for third-party linked devices, so
  messages only arrive while the foreground service holds the socket. If Android kills
  the process, messages show up on the next connect. Set battery usage to unrestricted.
- **Survive without the phone.** WhatsApp logs a linked device out when the primary phone
  has not been used for about 14 days. Re-pairing is the only fix.
- **Survive protocol changes.** whatsmeow is pinned to a WhatsApp Web version. When
  WhatsApp moves, the app starts failing with "client outdated" (405) and needs a rebuild
  with a newer whatsmeow.
- **Keep your number safe.** Unofficial clients can be rate-limited, restricted or banned.

## Build

Everything runs in GitHub Actions (`.github/workflows/build.yml`):

1. `bridge` job: installs Go, the Android NDK and gomobile, builds `wabridge.aar` with
   `-target=android/arm` (32-bit ARM), uploads it.
2. `apk` job: assembles the signed APK with `abiFilters "armeabi-v7a"` and publishes it to
   Releases as `WeChat-<version>-armeabi-v7a.apk`.

A failed build opens an issue with the tail of the log.

## Signing

`keystore/wchat.jks` is committed on purpose: this is a hobby app and the key has to stay
the same between builds so updates install over the old version. The password defaults
live in `app/build.gradle.kts` and can be overridden with the `WCHAT_STORE_PASSWORD` /
`WCHAT_KEY_PASSWORD` Gradle properties or environment variables. Anyone with this repo can
sign an APK that installs over yours; that is the trade for not needing repo secrets.

## Licence

GPL-3.0. whatsmeow is MPL-2.0, but it depends on `go.mau.fi/libsignal`, which is GPL-3.0,
so the combined APK is GPL-3.0. See `THIRD_PARTY_NOTICES.md`.
