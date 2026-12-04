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
| Sent the text itself with `SEND_SMS` after you pressed Send | **Opens Messages with the text filled in; you press send there.** `SEND_SMS` is a hard-restricted permission: Google Play refuses it unless the app is the default SMS app, and on a sideloaded install the user would also have to unlock "Allow restricted settings". Dropping it keeps the app publishable. The confirm card stays. |
| `minSdk` 30 |  `minSdk` 34, matching the other TenSeven apps |
| Sable appearance provider | Settings > Appearance: **Phone theme** (Material You colours and the phone's light/dark setting, default) or TenSeven's black and blue |
| App id `org.sableos.assistant`, signed by the ROM | `io.github.aimindseye.tenseven.cosgrove`, signed with your own release key |
| Shared the Sable design library (`org.sableos.design`) and Sable appearance provider | Small built-in theme (black with the TenSeven blue accent; follows the phone's light/dark setting) |
| Persona content provider for Command's `/cosgrove` | Removed |
| `org.sableos.assistant.action.ASK` | Renamed `io.github.aimindseye.tenseven.cosgrove.action.ASK`; a launcher can still send a question to it |

## Cannot work as an independent app, with alternatives

1. **Default digital assistant role (`config_defaultAssistant`, `android.app.role.ASSISTANT`).** The overlay set it at
   build time. A standalone app can register an `ACTION_ASSIST` activity (it does), but since Android 10 the
   "Digital assistant app" picker lists only apps that also provide a `VoiceInteractionService`, and the user must
   choose it in Settings > Apps > Default apps. *Alternative:* (a) add a minimal `VoiceInteractionService` and session
   service so Cosgrove appears in the picker (moderate work, no extra permissions beyond the manifest declarations;
   recommended as the next step); (b) until then, launch from the launcher or a shortcut.
2. **Long-press of the BlackBerry key opens Cosgrove (`config_longPressOnHomeBehavior = 3`).** This is a framework
   overlay and a platform key-handling patch; no app can change it. *Alternatives:* once Cosgrove is the digital
   assistant (item 1), Android's own assist gesture (power-button long press or home-hold, where the phone offers it)
   opens it; otherwise map a key or shortcut in TenSeven Launcher to the `...action.ASK` intent or the app.
3. **Pre-granted permissions at first boot (`default-permissions-sable-q25.xml`).** Standalone, the user is asked for
   microphone and contacts the first time each is needed (the code already does this). Nothing to port.
4. **`SEND_SMS` via the Assistant role, hard-restricted permission exemption.** See Changed. Only the default SMS app
   can hold it on Play. *Alternative:* leave it as "open in Messages" (current) or, if you want one-tap sending, make
   TenSeven a default-SMS-capable app, which is a much larger scope and is not recommended.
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

Cosgrove cannot read the screen, other apps' notifications, call history, or change settings: he has no accessibility
service and ignores the assist context. That was a deliberate privacy decision in SableOS and is kept.

## Needs your decision

- **Play Store:** declare READ_CONTACTS and RECORD_AUDIO in the Data safety form; the app sends your messages to the
  server or provider you configure, so describe that. `usesCleartextTraffic` is on for the home-network Ollama case.
