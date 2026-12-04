// From sherpa-onnx v2.0.3 (Apache-2.0, https://github.com/k2-fsa/sherpa-onnx, sherpa-onnx/kotlin-api). The native library
// finds these classes, fields and methods by name, so keep them exactly as they are and in step with the native version
// pinned in app/build.gradle.kts. Excluded from detekt, ktlint, Sonar and coverage.
package com.k2fsa.sherpa.onnx

data class HomophoneReplacerConfig(
    var dictDir: String = "", // unused
    var lexicon: String = "",
    var ruleFsts: String = "",
)
