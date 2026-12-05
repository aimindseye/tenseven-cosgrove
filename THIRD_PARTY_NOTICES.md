# Third-party notices

## Vosk (Apache-2.0)

On-device speech recognition for hold-to-talk uses `com.alphacephei:vosk-android` (https://alphacephei.com/vosk/),
Copyright Alpha Cephei Inc., Apache License 2.0. It pulls in JNA (`net.java.dev.jna`, dual-licensed LGPL-2.1 /
Apache-2.0; used here under Apache-2.0).

The small English speech model (`vosk-model-small-en-us-0.15`, Apache-2.0) is **not shipped in the APK**. The app
downloads it from https://alphacephei.com/vosk/models only when the owner taps "Download speech model" in Settings.

## sherpa-onnx and ONNX Runtime (Apache-2.0, MIT)

The optional second speech engine uses sherpa-onnx v2.0.3 (https://github.com/k2-fsa/sherpa-onnx, Apache-2.0): its
Kotlin API is vendored in `app/src/vendor/kotlin` and its native libraries (including Microsoft ONNX Runtime, MIT) are
downloaded and SHA-256 verified at build time from the GitHub release, not committed. See
`licences/sherpa-onnx-Apache-2.0.txt`. Archive handling uses Apache Commons Compress (Apache-2.0).

The NVIDIA Canary 180M Flash int8 model (CC BY 4.0, https://huggingface.co/nvidia/canary-180m-flash) is **not shipped
in the APK**; it is downloaded from the sherpa-onnx release only when the owner chooses it in Settings. The approach
was informed by the GPL-3.0 project juleshall4/atlas; no code from it is used.

## openminilaunch (Apache-2.0)

The messaging-app list and the draft links each app accepts (`core/MessagingApps.kt`, `platform/MessagingHandoff.kt`)
follow openminilaunch's messaging catalogue (https://github.com/katoaapps/openminilaunch, Apache-2.0). App names
belong to their owners and are used only to say where a text opens.

## Origin

Cosgrove's source was ported from the SableOS assistant app (`aimindseye/zinwaq25-sableos` and
`sableos-project/sableos-android`, Apache-2.0, same authors). The launcher icon and the avatar are original drawings
for this project.
