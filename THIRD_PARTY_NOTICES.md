# Third-party notices

## Vosk (Apache-2.0)

On-device speech recognition for hold-to-talk uses `com.alphacephei:vosk-android` (https://alphacephei.com/vosk/),
Copyright Alpha Cephei Inc., Apache License 2.0. It pulls in JNA (`net.java.dev.jna`, dual-licensed LGPL-2.1 /
Apache-2.0; used here under Apache-2.0).

The small English speech model (`vosk-model-small-en-us-0.15`, Apache-2.0) is **not shipped in the APK**. The app
downloads it from https://alphacephei.com/vosk/models only when the owner taps "Download speech model" in Settings.

## Origin

Cosgrove's source was ported from the SableOS assistant app (`aimindseye/zinwaq25-sableos` and
`sableos-project/sableos-android`, Apache-2.0, same authors). The launcher icon and the avatar are original drawings
for this project.
