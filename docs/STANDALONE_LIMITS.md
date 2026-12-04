# What changed when Cosgrove became a standalone app

In SableOS, Cosgrove was a system app: the ROM build signed it, granted it permissions at first boot, made it the
default assistant, and wired it into the launcher and the BlackBerry key. A normal app installed from GitHub or a
store gets none of that. This is what was kept, what was changed, and what cannot work, with the alternative.

## Kept as it was

Chat with Ollama, LM Studio, llama.cpp or a hosted OpenAI-style provider; settings and rename; the plain-http-only-on-
your-network rule; hold-to-talk with on-device Vosk (optional model download); contact lookup; "text Anna: running
late"; share-to-Cosgrove (`ACTION_SEND`); Enter / Shift+Enter / Menu / hold-Space keys; the avatar; 19 translations.

## Changed

| SableOS behaviour | Standalone behaviour |
| --- | --- |
| Sent the text itself with `SEND_SMS` after you pressed Send (permission granted by the ROM) | **Still sends, but only while Cosgrove is the phone's digital assistant**, after you press Send and with the user-granted `SEND_SMS` permission. Otherwise it opens Messages with the text filled in. Google Play allows `SEND_SMS` for the registered default assistant ([policy](https://support.google.com/googleplay/android-developer/answer/10208820)), subject to review; you must declare it in the Play Console permissions form, and the app must stop using it when it is no longer the assistant (it checks the role on every send). On a sideloaded install Android may also require "Allow restricted settings" before the permission can be granted. |
| `minSdk` 30 |  `minSdk` 34, matching the other TenSeven apps |
| Sable appearance provider | Settings > Appearance: **Phone theme** (Material You colours and the phone's light/dark setting, default) or TenSeven's black and blue |
| App id `org.sableos.assistant`, signed by the ROM | `io.github.aimindseye.tenseven.cosgrove`, signed with your own release key |
| Shared the Sable design library (`org.sableos.design`) and Sable appearance provider | Small built-in theme (black with the TenSeven blue accent; follows the phone's light/dark setting) |
| Persona content provider for Command's `/cosgrove` | Removed |
| `org.sableos.assistant.action.ASK` | Renamed `io.github.aimindseye.tenseven.cosgrove.action.ASK`; a launcher can still send a question to it |

## Cannot work as an independent app, with alternatives

1. **Default digital assistant role (`config_defaultAssistant`, `android.app.role.ASSISTANT`).** The overlay set it at
   build time. A standalone app registers an `ACTION_ASSIST` activity (it does) and the user chooses it in Settings >
   Apps > Default apps (Settings > Phone assistant in Cosgrove opens that screen). openminilaunch (another app that
   sends texts as the assistant) declares only an `ACTION_ASSIST` activity, which suggests that is enough on current
   Android, but this is **not yet checked on a device**; if Cosgrove does not appear in the picker, the fallback is
   a minimal `VoiceInteractionService`. Until the role is held, texts open in Messages.
2. **Long-press of the BlackBerry key opens Cosgrove (`config_longPressOnHomeBehavior = 3`).** This is a framework
   overlay and a platform key-handling patch; no app can change it. *Alternatives:* once Cosgrove is the digital
   assistant (item 1), Android's own assist gesture (power-button long press or home-hold, where the phone offers it)
   opens it; otherwise map a key or shortcut in TenSeven Launcher to the `...action.ASK` intent or the app.
3. **Pre-granted permissions at first boot (`default-permissions-sable-q25.xml`).** Standalone, the user is asked for
   microphone and contacts the first time each is needed (the code already does this). Nothing to port.
4. **`SEND_SMS` granted by the ROM, and its hard-restricted exemption.** Standalone, the user grants it, and only
   while Cosgrove is the assistant (see Changed). Play may still refuse the declaration; the fallback is the
   Messages hand-off, which needs no permission.
5. **Command (`/cosgrove`, `/ask`) in Sable Launcher and the live persona name.** It read Cosgrove's name from
   `PersonaProvider`, a provider inside the Sable ecosystem. *Alternative:* TenSeven Launcher can add a command that
   sends `...action.ASK` with `EXTRA_TEXT`; the launcher would keep its own copy of the assistant's name, or the
   provider can be added back with a `signature` permission once both apps share a signing key (they will, if you sign
   both with the TenSeven release key).
6. **Hub, Start and Active Frames integration** (answers or suggestions surfaced in Sable Hub) and the **Sable
   appearance provider** (system-wide theme, corner style, font). Those are SableOS-only services. *Alternative:* a
   TenSeven companion-discovery contract between the launcher and Cosgrove (the launcher branch
   `tenseven-m2a-companion-discovery` suggests one is planned); theme can follow the launcher's exported tokens later.
7. **The `design` module's hardware-key behaviour** (focus rings, list keys, Titan/Q25 profiles, responsive short-window
   rules). Not carried over; Cosgrove uses simple Compose components and the keys listed above. If a field on the Titan 2
   needs more key handling, add it in `ui/`.
8. **ROM-image size tuning** (R8 for dynamic partitions, one ABI). The release build still shrinks and ships
   `arm64-v8a` only (Titan 2 and Q25 are arm64); drop the ABI filter if you want to run it on x86 emulators or 32-bit
   phones, at the cost of a larger APK.

## Things that were never possible (and still are not)

Cosgrove cannot read the screen, other apps' notifications, incoming texts, call history, or change settings: he has no accessibility
service and ignores the assist context. That was a deliberate privacy decision in SableOS and is kept.

## Needs your decision

- **Play Store:** complete the SMS/Call Log permissions declaration for `SEND_SMS` (default assistant handler) and
  declare READ_CONTACTS and RECORD_AUDIO in the Data safety form; the app sends your messages to the
  server or provider you configure, so describe that. `usesCleartextTraffic` is on for the home-network Ollama case.
