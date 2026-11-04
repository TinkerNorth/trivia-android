import org.gradle.api.provider.ValueSource
import org.gradle.api.provider.ValueSourceParameters
import org.gradle.process.ExecOperations
import java.io.ByteArrayOutputStream
import javax.inject.Inject

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

// Firebase plugins only apply when google-services.json is present so local builds without Firebase still work.
val googleServicesJson = file("google-services.json")
val firebaseEnabled = googleServicesJson.exists()
if (firebaseEnabled) {
    apply(plugin = "com.google.gms.google-services")
    apply(plugin = "com.google.firebase.crashlytics")
}

// Config-cache safe: git runs inside a ValueSource and env vars come from providers, so the version is
// not read via process/exec state at configuration time the way System.getenv/ProcessBuilder would be.
abstract class GitDescribeValueSource : ValueSource<String, ValueSourceParameters.None> {
    @get:Inject abstract val execOps: ExecOperations

    override fun obtain(): String {
        val stdout = ByteArrayOutputStream()
        val ran =
            runCatching {
                execOps.exec {
                    commandLine("git", "describe", "--tags", "--match", "[0-9]*.[0-9]*.[0-9]*", "--abbrev=0")
                    standardOutput = stdout
                    errorOutput = ByteArrayOutputStream()
                    isIgnoreExitValue = true
                }
            }
        return if (ran.isSuccess) stdout.toString().trim() else ""
    }
}

data class ResolvedVersion(
    val code: Int,
    val name: String,
)

fun resolveVersion(): ResolvedVersion {
    val envCode = providers.environmentVariable("TRIVIA_VERSION_CODE").orNull?.toIntOrNull()
    val envName = providers.environmentVariable("TRIVIA_VERSION_NAME").orNull?.takeIf { it.isNotBlank() }
    if (envCode != null && envName != null) return ResolvedVersion(envCode, envName)

    val describe = providers.of(GitDescribeValueSource::class.java) {}.get()
    val match =
        Regex("^(\\d+)\\.(\\d+)\\.(\\d+)").find(describe) ?: return ResolvedVersion(1, "0.0.0")
    val (major, minor, patch) = match.destructured
    return ResolvedVersion(
        code = (major.toInt() * 10000 + minor.toInt() * 100 + patch.toInt()).coerceAtLeast(1),
        name = describe,
    )
}

val resolvedVersion = resolveVersion()

android {
    namespace = "com.tinkernorth.trivia"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.tinkernorth.trivia"
        minSdk = 24
        targetSdk = 37
        versionCode = resolvedVersion.code
        versionName = resolvedVersion.name

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Orchestrator wipes app data (prefs, stores) between tests.
        testInstrumentationRunnerArguments["clearPackageData"] = "true"

        ndk {
            // The on-device segmentation runtime is native code, and many TV devices run a 32-bit
            // (armeabi-v7a) userspace.
            abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64")
        }
    }

    // Distribution channel decides how the donate screen takes money and who delivers updates.
    // Both flavors ship the same touchpoints from src/main and their own implementations: github
    // links out to external payment rails and checks GitHub Releases for updates, play sells tips
    // through Play Billing, which Google Play's Payments policy requires of Play-distributed apps,
    // and leaves updates to the store. External payment links never compile into the Play artifact.
    flavorDimensions += "distribution"
    productFlavors {
        create("github") {
            dimension = "distribution"
            isDefault = true
        }
        create("play") {
            dimension = "distribution"
        }
    }

    signingConfigs {
        val keystoreFile = providers.environmentVariable("TRIVIA_KEYSTORE_FILE").orNull?.takeIf { it.isNotBlank() }
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = providers.environmentVariable("TRIVIA_KEYSTORE_PASSWORD").orNull
                keyAlias = providers.environmentVariable("TRIVIA_KEY_ALIAS").orNull
                keyPassword = providers.environmentVariable("TRIVIA_KEY_PASSWORD").orNull
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
            // Every Kotlin warning (deprecations, unchecked casts, redundant code) fails the build:
            // the tree carries none, and the few deprecated platform calls that have no
            // replacement below their API gate are each marked in place with the reason.
            allWarningsAsErrors.set(true)
        }
    }
    buildFeatures {
        viewBinding = true
        // BuildConfig.DEBUG gates cleartext to a local server and Settings reads BuildConfig.VERSION_*;
        // AGP 8 makes BuildConfig opt-in.
        buildConfig = true
    }
    androidResources {
        // The segmentation model is memory-mapped straight out of the APK, which only works when
        // it is stored uncompressed.
        noCompress += "tflite"
    }
    packaging {
        jniLibs {
            // Map the 16KB-aligned .so straight from the APK instead of extracting to disk on install.
            useLegacyPackaging = false
        }
    }

    lint {
        error += "MissingTranslation"
        abortOnError = true
        checkReleaseBuilds = true
        // Lint warnings fail the build like errors do: the tree carries zero, and a new one
        // is fixed at its cause rather than tolerated.
        warningsAsErrors = true
        // The three upstream-availability checks are the exception, because they are not
        // statements about this code: they fire when someone else publishes a release, so a
        // pull request that was green turns red with nothing changed here and no cause to
        // fix. Gating on them leaves only two answers, a marker in the catalog or an
        // unplanned bump inside an unrelated change, and both are worse than the finding.
        // They stay on and stay in the report CI uploads, so the signal is still on every
        // run; .github/dependabot.yml is what acts on it, weekly, as a pull request that
        // carries the diff and its own verification.
        informational +=
            listOf(
                "AndroidGradlePluginVersion",
                "GradleDependency",
                "NewerVersionAvailable",
            )
    }

    testOptions {
        unitTests {
            isReturnDefaultValues = true
            // The API contract tests read the schemas, fixtures and sample server under api/
            // at the repository root. The folder is a declared input as well as a system
            // property, so editing a fixture reruns them instead of leaving them up to date.
            val apiDirectory = rootProject.layout.projectDirectory.dir("api")
            all { test ->
                test.inputs
                    .dir(apiDirectory)
                    .withPathSensitivity(PathSensitivity.RELATIVE)
                    .withPropertyName("apiContract")
                test.systemProperty("trivia.apiDir", apiDirectory.asFile.absolutePath)
                // The theme tests read the bundled theme documents and the defaults table of
                // docs/api.md straight from the tree, so editing either reruns them as well.
                test.inputs
                    .dir(layout.projectDirectory.dir("src/main/res/raw"))
                    .withPathSensitivity(PathSensitivity.RELATIVE)
                    .withPropertyName("bundledRawResources")
                test.inputs
                    .file(rootProject.layout.projectDirectory.file("docs/api.md"))
                    .withPathSensitivity(PathSensitivity.RELATIVE)
                    .withPropertyName("apiDocument")
            }
        }
        // Run each instrumented test in its own process via Android Test Orchestrator,
        // clearing app state between them, so one test's session and stores never leak
        // into the next.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.navigation.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    // The music that loops under the slides; only Media3's stable API is used.
    implementation(libs.androidx.media3.exoplayer)
    // QR codes for web addresses: most TVs have no browser, so a link shows as a code a phone can scan.
    // The tests decode every code with the same library.
    implementation(libs.zxing.core)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Firebase SDKs always on classpath; controller no-ops when google-services.json is absent.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    // Firebase Analytics is deliberately omitted: it would auto-inject AD_ID permission and break the zero-analytics privacy posture.
    // Google Play's Payments policy requires Play-distributed apps to sell digital goods through
    // Play Billing, so the client (and the BILLING permission its manifest merges in) rides the
    // `play` flavor only; the github flavor keeps its external donation links.
    "playImplementation"(libs.billing)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockk)
    testImplementation(libs.turbine)
    // An in-process HTTP server (and certificates for its HTTPS side) to hold the HTTP client to
    // the contract's transport rules; never on the app's classpath.
    testImplementation(libs.okhttp.mockwebserver3)
    testImplementation(libs.okhttp.tls)
    // Validates api/fixtures and api/sample against api/schema; never on the app's classpath.
    testImplementation(libs.json.schema.validator)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    // The same in-process server, run on the device so the client is checked against Android's own
    // HttpURLConnection rather than the JDK's.
    androidTestImplementation(libs.okhttp.mockwebserver3)
    androidTestUtil(libs.androidx.test.orchestrator)
    constraints {
        // Firebase brings okio 3.4.0, older than the in-process test server needs (OkHttp 5 uses okio
        // 3.16's Socket), and an instrumented test runs on the okio the app ships: a test APK cannot carry
        // its own copy of a library the app has. Debug builds, the ones instrumented, take the okio OkHttp
        // asks for; release builds keep Firebase's.
        add("debugImplementation", libs.okio)
    }
}

ktlint {
    android.set(true)
    verbose.set(true)
}

detekt {
    config.setFrom(files("detekt.yml"))
    buildUponDefaultConfig = true
    allRules = false
}

tasks.withType<Test>().configureEach {
    maxHeapSize = "1g"
    // An OOM in a test worker must kill the worker loudly, not wedge the
    // JVM mid-instrumentation and hang the build until a CI timeout.
    jvmArgs("-XX:+ExitOnOutOfMemoryError")
}

tasks.configureEach {
    if (name.startsWith("lintAnalyze")) {
        // With both variants linted in one run, lint's analysis of one has read the other's generated
        // sources (KSP's output, and the components Hilt writes) while they were still being rewritten, and
        // the half-written or missing file crashed lint. Analysis waits for any code generation in the same
        // run instead.
        mustRunAfter(tasks.matching { it.name.startsWith("ksp") || it.name.startsWith("hiltJavaCompile") })
    }
}
