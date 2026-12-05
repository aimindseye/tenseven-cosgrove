# Security

Please report a vulnerability privately through GitHub: **Security > Report a vulnerability** on
https://github.com/aimindseye/tenseven-cosgrove (private vulnerability reporting must be switched on under
Settings > Code security). Do not open a public issue for it.

TenSeven Cosgrove is a chat assistant, so it handles your questions and, if you use a hosted provider, an API key.
Its design limits what it can do with them:

- **You choose where your messages go.** Either a server on your own network (Ollama, LM Studio, llama.cpp), or a
  hosted provider under your own API key. There is no Cosgrove server, no analytics and no account.
- **Plain http only on your own network.** `ServerAddress.allowed` refuses `http://` to anything outside a private
  address, so a hosted provider is always reached over https. (The manifest allows cleartext traffic only for that
  home-network case.)
- **Conversations are kept in memory only** and are gone when you start a new one or close the app.
- **The API key stays on the phone.** It lives in the app's private preferences. Cloud backup and device-to-device
  transfer are both off (`allowBackup=false`, `data_extraction_rules.xml`).
- **Voice is on-device.** The microphone is open only while you hold Space or Talk. Speech is recognized on the
  phone by Vosk (small) or sherpa-onnx (Canary 180M, optional); no sound leaves it. There is no wake word and nothing listens in the background. Each speech model
  is downloaded only when you ask (Vosk from alphacephei.com, Canary from GitHub), and is checked against a built-in
  SHA-256 (and size) before it is unpacked, and for paths that would leave its folder.
- **Contacts stay on the phone.** They are read only to find who a text is for; they never reach the model.
- **A text is sent only when you press Send**, with Messages chosen, Send automatically on and the SEND_SMS permission
  you granted; otherwise it opens in the chosen messaging app for you to send there. Cosgrove is installed from
  GitHub, not Google Play. Other messaging apps get only a draft link or a share intent; Cosgrove reads nothing back
  from them. It can read no SMS and no call log.
  CI fails if the release APK requests READ_SMS, RECEIVE_SMS, call-log, call or location permissions.
- **No accessibility service, no screen reading** (the assist context is ignored), no root, no background service.

In scope: anything that could leak conversations, the API key, contacts or audio; intents other apps can send
(`ACTION_SEND`, `ACTION_ASSIST`, `...action.ASK`); the speech-model download and unpacking; and the build, signing
and CI configuration. Out of scope: bugs in Android, in the model providers, or in other apps.
