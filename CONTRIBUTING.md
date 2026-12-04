# Contributing

TenSeven Cosgrove is a small, private-by-design AI assistant for the Unihertz Titan 2 and other keyboard phones. The
most useful contributions are fixes found on a real device, new provider compatibility, and tests for `core/`.

## Workflow

1. Branch from `main`; one change per pull request.
2. Before you push:
   - `bash tests/run.sh`
   - `./gradlew :app:testDebugUnitTest :app:lintDebug :app:detekt :app:ktlintCheck -Ptenseven.strictQuality=true`
3. The CI workflows run on the pull request (Android, Checks, CodeQL, Security, SonarCloud). Docs-only changes
   skip the build.
4. Keep decisions in pure Kotlin with a unit test (`core/`), and Android calls in `platform/`, `ui/` and the activity.

## Code style

- `.editorconfig` is authoritative: UTF-8, LF, 4-space Kotlin, `ktlint_official`. Composables are PascalCase.
- detekt uses SableOS's `config/detekt.yml` unchanged (provenance in `config/DETEKT_PROVENANCE.env`) plus
  `config/detekt-tenseven.yml`. `config/detekt-baseline.xml` is empty and must stay empty.
- Explicit imports, named constants instead of magic numbers, no blanket `@Suppress`.
- Translations: add every new string key to `AssistantText.EN`, `values/strings.xml` and every `values-<lang>`.

## Rules that do not bend

- No analytics, no accessibility service, no SMS reading, no background listening. A text is sent only after the
  owner presses Send and only while Cosgrove holds the assistant role.
- Conversations are never written to storage; the API key is never logged, backed up or sent anywhere but the
  provider the owner chose.
- No keys, keystores, device identifiers or personal data in the repository. Releases are signed locally with
  `tools/build-release.sh`.
- Code from another project comes in only with a compatible licence and a line in `THIRD_PARTY_NOTICES.md`.
