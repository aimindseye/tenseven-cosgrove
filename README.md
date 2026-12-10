# TenSeven Cosgrove

[![Android](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/android.yml/badge.svg)](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/android.yml)
[![Checks](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/checks.yml/badge.svg)](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/checks.yml)
[![CodeQL](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/codeql.yml/badge.svg)](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/codeql.yml)
[![Security](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/security.yml/badge.svg)](https://github.com/aimindseye/tenseven-cosgrove/actions/workflows/security.yml)
[![Quality Gate Status](https://sonarcloud.io/api/project_badges/measure?project=aimindseye_tenseven-cosgrove&metric=alert_status)](https://sonarcloud.io/summary/new_code?id=aimindseye_tenseven-cosgrove)
[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Platform: Android 14+](https://img.shields.io/badge/Platform-Android_14+-167C80.svg)](#status)
[![Privacy: no cloud, no analytics](https://img.shields.io/badge/Privacy-no_cloud_no_analytics-555.svg)](SECURITY.md)

Cosgrove is a discreet, butler-style AI assistant for phones with a physical keyboard (built for the Unihertz Titan 2).
You pick where the answers come from: a model on your own network, or a hosted provider under your own key.
There is no Cosgrove account, server or analytics.

## What it does

- **Chat** with Ollama, LM Studio, llama.cpp or any server with an OpenAI-style API, or a hosted provider with your key.
  Plain http is accepted only for addresses on your own network; hosted providers are always https.
- **Hold to talk.** Hold Space in an empty box (or the Talk button) and speak. Speech is recognized on the phone. Pick a model in
  Settings: Vosk small (40 MB, English) or Canary 180M (154 MB, English, German, Spanish, French, with punctuation);
  either is downloaded only when you ask for it. The Canary engine adds about 12 MB of native libraries to the APK. No wake word, nothing listens in the
  background.
- **Prepare a text.** "text Anna: running late", "/send Anna on WhatsApp: running late", or said aloud ("text Anna on
  WhatsApp running late", read on the phone when no model is set up) finds the contact and shows a confirm card.
  With Messages and **Send automatically** on, **Send text** sends it from your SIM; WhatsApp, Signal, Molly,
  Telegram, LINE and other messaging apps open with the text filled in, for you to send there (Settings > Texts).
  Contacts never reach the model.
- **Answers from the phone, no model needed.** These work even with no server or provider set up, and nothing in
  them reaches a model:
  - "Anna's number", "Anna's email", "where does Anna live", "when is Anna's birthday" (contacts; Work contacts
    give numbers and emails only, marked "(Work)").
  - "when did I last text Anna" (the newest SMS with her, read on the phone).
  - "how does my evening look", "do I have meetings this afternoon", "what's on tomorrow": the phone's calendars,
    plus TenSeven Calendar's events and TenSeven Tasks' tasks due, Personal and Work, once those apps share them
    ([docs/TENSEVEN_AGENDA.md](docs/TENSEVEN_AGENDA.md)). Work items are marked "(Work)", tasks with ☐.
  - "alarm 6:30 am", "wake me up at 7 pm", "timer 10 minutes" (handed to the Clock app).
  - `/help` lists them. The questions are understood in English; answers use the phone's language.

  Each permission is asked the first time a question needs it.
- **Quick bar from anywhere.** Pick Cosgrove as the phone's digital assistant and the assist gesture opens a bar over
  the current app: ask him something, or type `@Anna`, then the message, then Send.
- **Share to Cosgrove** from any app's share sheet.
- **Phone theme** by default (Material You and light/dark); TenSeven black and blue is a choice in Settings > Appearance.
- Keys: Enter sends, Shift+Enter is a new line, Menu opens Settings, hold Space (empty box) talks.
- Conversations live in memory only. Rename him in Settings.

## Status

Ported from the SableOS assistant app, with its unit tests. Unit tests, Android Lint, detekt, ktlint and the release
build pass. **Not yet tested on a device as a standalone app.** Check on a Titan 2: Ollama on the home network, a hosted
provider, voice download and hold-to-talk, a contact text, and share-to-Cosgrove. What changed from the SableOS system
app, and what cannot work without the ROM, is in [docs/STANDALONE_LIMITS.md](docs/STANDALONE_LIMITS.md).

- Package: `io.github.aimindseye.tenseven.cosgrove`. `minSdk` 34 (Android 14, like the other TenSeven apps), arm64 only.
- Installed from GitHub releases, not Google Play.
- Permissions: INTERNET, READ_CONTACTS, RECORD_AUDIO, SEND_SMS (only after you press Send), READ_SMS ("when did I last
  text…"), READ_CALENDAR (agenda questions), SET_ALARM (no prompt), and the TenSeven `READ_AGENDA` signature
  permission (TenSeven Calendar and Tasks). Each prompt appears only the first time a question needs it. No incoming-SMS,
  call log, calling, location or accessibility.
- Work profile: Cosgrove stays in Personal. It finds Work contacts through Android's work-contacts search (allowed by
  default in TenSeven Spaces) and Work calendar and tasks through TenSeven Calendar and Tasks, whose Work copies
  TenSeven Spaces connects to their Personal copies.

## Configure AI on the phone

There is one APK for all providers. Open Settings > AI, choose a provider, enter its complete API base address
and API key if needed, and explicitly select or enter a model. No AI provider, address, key or model is seeded.
Existing saved custom profiles are retained. A hosted profile from an older version may need its API address entered.

Local only is enabled by default. Keep it on for a private-network server. To use a hosted provider, explicitly
turn it off and save the configuration. All requests go to the saved server; there is no automatic fallback.

Save & test connection retrieves the model catalog without sending a chat message. Once a selected model is
available, Test AI response opens an empty message field. Only an explicitly submitted message is sent to the
configured server. A received text response verifies the response format, not how the server generated it.

## Release (GitHub install, signed)

Same script usage as `tenseven-launcher` and `tenseven-keyboard`. Use the same release keystore
(`~/tenseven-release-2.jks`, alias `tenseven`) and never commit it.

```bash
bash tools/build-release.sh KEYSTORE ALIAS VERSION [VERSION_CODE]
# example: bash tools/build-release.sh ~/tenseven-release-2.jks tenseven 0.1.0
```

It asks for the keystore password (or reads `TENSEVEN_KEYSTORE_PASSWORD`), runs the tests and lint, builds the signed
release, checks the signature, package name, version and that it is not debuggable, then writes
`TenSeven-Cosgrove-VERSION.apk`, `SHA256SUMS` and `SOURCE_COMMIT.txt` to
`~/Downloads/tenseven-cosgrove-release/VERSION` (override with `TENSEVEN_RELEASE_DIR`) and prints the `gh release create`
command. VERSION_CODE defaults to MAJOR*10000 + MINOR*100 + PATCH. The repository must have no uncommitted tracked
changes. You can also use a git-ignored `keystore.properties` or the `TENSEVEN_KEYSTORE*` environment variables. Use the
same key for every release: Android refuses to update an app signed with a different one.

## Quality and CI

| Workflow | What it checks |
| --- | --- |
| Android | Unit tests, debug and release builds, Android Lint, detekt, ktlint, Kover coverage, and that the release APK is not debuggable and requests no incoming-SMS, call-log, calling or location permission |
| Checks | `tests/run.sh`: shellcheck, XML, no tracked keys or `local.properties`, no forbidden permissions |
| CodeQL | GitHub code scanning for Kotlin (security-and-quality queries), weekly and on code changes |
| Security | Gitleaks over the whole history and a MobSF source scan, weekly and on every change |
| SonarCloud | Quality gate with Kover coverage and Lint (needs the `SONAR_TOKEN` secret) |

Dependabot opens weekly updates for Gradle and GitHub Actions. Every action is pinned to a commit. detekt uses SableOS's
configuration unchanged and the baseline is empty. Gradle retries Maven Central up to 8 times on HTTP 429. Run the same
gates locally:

```sh
bash tests/run.sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:ktlintCheck -Ptenseven.strictQuality=true
```

See [CONTRIBUTING.md](CONTRIBUTING.md) and [SECURITY.md](SECURITY.md). Licensed under the [Apache License 2.0](LICENSE).
