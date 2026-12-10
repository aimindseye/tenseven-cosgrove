import java.security.KeyStore
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kover)
}
// Release signing, same scheme as tenseven-launcher. The key never lives in this repository: either a
// keystore.properties file at the repository root (git-ignored) with storeFile, storePassword, keyAlias and
// keyPassword, or the environment variables TENSEVEN_KEYSTORE, TENSEVEN_KEYSTORE_PASSWORD, TENSEVEN_KEY_ALIAS and
// TENSEVEN_KEY_PASSWORD. With neither, the release build is left unsigned. See README.md.
val keystoreProperties =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }

fun signingValue(
    property: String,
    variable: String,
): String? = (keystoreProperties.getProperty(property) ?: System.getenv(variable))?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "TENSEVEN_KEYSTORE")
val releaseStorePassword = signingValue("storePassword", "TENSEVEN_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "TENSEVEN_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "TENSEVEN_KEY_PASSWORD")
// sherpa-onnx's native speech engine (Apache-2.0) is not on Maven Central, so the build downloads the pinned release,
// checks its SHA-256 and unpacks only the two arm64 libraries the app needs. Bump the version, the hash and the vendored
// Kotlin API under src/vendor together (see THIRD_PARTY_NOTICES.md).
val sherpaOnnxVersion = "2.0.3"
val sherpaOnnxSha256 = "2a30b222abae6d5cf544df4a1c27944279449c25dbb9c755097189cb45db1df0"
val sherpaOnnxArchive = layout.buildDirectory.file("sherpa/sherpa-onnx-android.tar.bz2")

val downloadSherpaOnnx by tasks.registering {
    val archive = sherpaOnnxArchive.get().asFile
    val url =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/v$sherpaOnnxVersion/" +
            "sherpa-onnx-v$sherpaOnnxVersion-android.tar.bz2"
    inputs.property("sha256", sherpaOnnxSha256)
    outputs.file(archive)
    doLast {
        fun sha256(file: File): String =
            MessageDigest
                .getInstance("SHA-256")
                .digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
        if (!archive.isFile || sha256(archive) != sherpaOnnxSha256) {
            archive.parentFile.mkdirs()
            var attempt = 0
            while (!archive.isFile || sha256(archive) != sherpaOnnxSha256) {
                attempt++
                runCatching { uri(url).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } } }
                if (attempt >= 4 && (!archive.isFile || sha256(archive) != sherpaOnnxSha256)) {
                    archive.delete()
                    throw GradleException("Could not download sherpa-onnx $sherpaOnnxVersion with the expected SHA-256 from $url")
                }
                if (!archive.isFile || sha256(archive) != sherpaOnnxSha256) Thread.sleep(attempt * 3000L)
            }
        }
    }
}

val unpackSherpaOnnx by tasks.registering(Copy::class) {
    dependsOn(downloadSherpaOnnx)
    from(tarTree(resources.bzip2(sherpaOnnxArchive.get().asFile))) {
        include("**/jniLibs/arm64-v8a/libonnxruntime.so", "**/jniLibs/arm64-v8a/libsherpa-onnx-jni.so")
    }
    into(layout.buildDirectory.dir("sherpa/unpacked"))
    includeEmptyDirs = false
}

tasks.named("preBuild") { dependsOn(unpackSherpaOnnx) }

val releaseSigned =
    releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

// Owner-local release binding. Never put the owner's endpoint in tracked source.
val privateGatewayBase = providers.gradleProperty("tenseven.privateGatewayBase").orElse("").get()
val privateGatewayPattern = Regex("https://[a-z0-9-]+[.][a-z0-9-]+[.]ts[.]net:8443/v1")
check(privateGatewayBase.isEmpty() || privateGatewayPattern.matches(privateGatewayBase)) {
    "Invalid private gateway release endpoint"
}

// Explicit general-provider build; a bound private APK cannot enable general networking.
val generalProviders = providers.gradleProperty("tenseven.generalProviders").orElse("false").get()
check(generalProviders in setOf("true", "false")) { "Invalid general-provider build flag" }
check(generalProviders == "false" || privateGatewayBase.isEmpty()) { "Private and general builds are mutually exclusive" }

android {
    namespace = "io.github.aimindseye.tenseven.cosgrove"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.aimindseye.tenseven.cosgrove"
        buildConfigField("boolean", "GENERAL_PROVIDERS", generalProviders)
        minSdk = 34
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // tools/build-release.sh passes -Ptenseven.versionName and -Ptenseven.versionCode for a release.
        versionCode = (project.findProperty("tenseven.versionCode") as String?)?.toInt() ?: 1
        versionName = (project.findProperty("tenseven.versionName") as String?) ?: "0.1.0"
        // Vosk and sherpa-onnx are native; the Titan 2 is arm64, and one ABI keeps the APK small.
        ndk {
            abiFilters += "arm64-v8a"
        }
    }

    sourceSets.getByName("main") {
        // The native engine's Kotlin API, vendored from the same sherpa-onnx release.
        java.srcDir("src/vendor/kotlin")
        jniLibs.srcDir(layout.buildDirectory.dir("sherpa/unpacked/jniLibs"))
    }

    signingConfigs {
        if (releaseSigned) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            enableAndroidTestCoverage = providers.gradleProperty("tenseven.c1DeviceCoverage").orElse("false").get() == "true"
            val debugBase = if (generalProviders == "true") "" else "https://private-gateway.invalid:8443/v1"
            buildConfigField("String", "PRIVATE_GATEWAY_BASE", "\"$debugBase\"")
        }
        release {
            buildConfigField("String", "PRIVATE_GATEWAY_BASE", "\"$privateGatewayBase\"")
            if (releaseSigned) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        allWarningsAsErrors = true
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }

    lint {
        checkTestSources = false
    }
}

// The vendored sherpa-onnx Kotlin API is third-party code; it does not count towards coverage.
kover {
    reports {
        filters {
            excludes {
                packages("com.k2fsa.sherpa.onnx")
            }
        }
    }
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.vosk.android)
    implementation(libs.commons.compress)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

/** The upload certificate registered in the Android Developer Console (the TenSeven key); override with TENSEVEN_CERT_SHA256. */
val registeredTensevenCertificateSha256 =
    System.getenv("TENSEVEN_CERT_SHA256")?.lowercase()?.takeIf { it.isNotBlank() }
        ?: "9b2047390e5aa77537b8e8875cdfd3c2c72d0a0715e172a7f77457fc4300f292"

// CI assembles unsigned candidates. When real signing credentials are supplied, fail before packaging if they do
// not belong to the registered TenSeven release key.
if (releaseSigned) {
    val verifyRegisteredReleaseKey by tasks.registering {
        group = "verification"
        description = "Verify the signing keystore matches the registered TenSeven certificate"
        doLast {
            val file = rootProject.file(releaseStoreFile!!)
            check(file.isFile) { "Signing keystore is missing" }
            val keystore = KeyStore.getInstance(file, releaseStorePassword!!.toCharArray())
            val certificate = keystore.getCertificate(releaseKeyAlias!!) ?: error("Release key alias was not found")
            val actual =
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(certificate.encoded)
                    .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            check(actual == registeredTensevenCertificateSha256) {
                "Wrong release signing certificate: expected the registered SHA-256; got $actual"
            }
            println("Registered TenSeven signing certificate verified: $actual")
        }
    }
    tasks.matching { it.name in setOf("packageRelease", "signReleaseBundle") }.configureEach {
        dependsOn(verifyRegisteredReleaseKey)
    }
}
