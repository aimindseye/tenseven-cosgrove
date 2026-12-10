# Security

Please report a vulnerability privately through GitHub: **Security > Report a vulnerability** on
https://github.com/aimindseye/tenseven-cosgrove (private vulnerability reporting must be switched on under
Settings > Code security). Do not open a public issue for it.

TenSeven Cosgrove is a chat assistant, so it handles your questions and, if you use a hosted provider, an API key.
Its design limits what it can do with them:

- **You choose where your messages go.** Either a server on your own network (Ollama, LM Studio, llama.cpp), or a
  hosted provider under your own API key. There is no Cosgrove server, no analytics and no account.
- **Runtime AI policy.** The owner enters the server address and credential in the app. Local only defaults on,
  rejects hosted providers and requires local host/address classification and a local DNS resolution check.
  The HTTP client uses no proxy or redirect and never falls back to another provider. Plain HTTP is limited to
  local, credential-free connections. Hosted providers and any bearer credential require HTTPS with normal
  certificate validation. The DNS check is a preflight, not socket-level DNS pinning; a trusted local DNS and
  network-side egress policy remain necessary for strict isolation. The app cannot attest a custom server's
  downstream routing. No private endpoint or credential format is embedded at build time.
- **Manual connection checks.** Model discovery sends no chat content. A response check sends only the
  explicitly entered message to the saved server, not conversation history or a hardcoded pilot prompt.
- **Conversations are kept in memory only** and are gone when you start a new one or close the app.
- **The API key stays on the phone.** It lives in the app's private preferences. Cloud backup and device-to-device
  transfer are both off (`allowBackup=false`, `data_extraction_rules.xml`).
- **Voice is on-device.** The microphone is open only while you hold Space or Talk. Speech is recognized on the
  phone by Vosk (small) or sherpa-onnx (Canary 180M, optional); no sound leaves it. There is no wake word and nothing listens in the background. Each speech model
  is downloaded only when you ask (Vosk from alphacephei.com, Canary from GitHub), and is checked against a built-in
  SHA-256 (and size) before it is unpacked, and for paths that would leave its folder.
- **Contacts stay on the phone.** They are read only to find who a text is for or to answer a question about a
  contact ("Anna's number"); they never reach the model. Work contacts come through Android's work-contacts search,
  which gives names, numbers and emails only.
- **Phone questions are answered on the phone, with no model.** "When did I last text Anna" reads SMS (READ_SMS),
  "how does my evening look" reads the calendars (READ_CALENDAR); each is asked the first time it is needed, only the
  rows for that question are read, and nothing is stored or sent anywhere. Alarms and timers are handed to the Clock
  app. These answers are never passed to the model.
- **TenSeven Calendar and Tasks items** (Personal and Work) are read through providers guarded by
  `io.github.aimindseye.tenseven.permission.READ_AGENDA`, a `signature` permission: only apps signed with the same
  TenSeven key can read them. See [docs/TENSEVEN_AGENDA.md](docs/TENSEVEN_AGENDA.md).
- **A text is sent only when you press Send**, with Messages chosen, Send automatically on and the SEND_SMS permission
  you granted; otherwise it opens in the chosen messaging app for you to send there. Cosgrove is installed from
  GitHub, not Google Play. Other messaging apps get only a draft link or a share intent; Cosgrove reads nothing back
  from them. It never listens for incoming texts and cannot read the call log.
  CI fails if the release APK requests RECEIVE_SMS, call-log, calling or location permissions.
- **No accessibility service, no screen reading** (the assist context is ignored), no root, no background service.

In scope: anything that could leak conversations, the API key, contacts, texts, calendar or task items, or audio; intents other apps can send
(`ACTION_SEND`, `ACTION_ASSIST`, `...action.ASK`); the speech-model download and unpacking; and the build, signing
and CI configuration. Out of scope: bugs in Android, in the model providers, or in other apps.
