import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    id("io.github.takahirom.roborazzi")
}

// Claude API key: read from local.properties (gitignored), never hardcoded.
// local.properties line:  CLAUDE_API_KEY=sk-ant-...
// api-proxy spec §2: the key is compiled in ONLY for a debug build that also sets USE_DIRECT_KEY=true (owner testing,
// evaluation scripts). Every other build, and every release build, calls the proxy at AI_BASE_URL and carries no key.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val claudeApiKey: String = localProperties.getProperty("CLAUDE_API_KEY", "")
val useDirectKey: Boolean = localProperties.getProperty("USE_DIRECT_KEY", "false").trim().equals("true", ignoreCase = true)
val aiBaseUrl: String = localProperties.getProperty("AI_BASE_URL", "https://api.autofitmy.com").trim()
fun quoted(value: String) = "\"${value.replace("\"", "\\\"")}\""

android {
    namespace = "com.autofit"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        // google-signin spec D1: Firebase is registered under com.autofitmy. namespace (R, BuildConfig package) stays com.autofit.
        applicationId = "com.autofitmy"
        // 26 is Health Connect's minimum, and it also makes java.time available without desugaring.
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "AI_BASE_URL", quoted(aiBaseUrl))
        // Empty unless the debug block below fills it: a release APK never contains an Anthropic key.
        buildConfigField("String", "CLAUDE_API_KEY", quoted(""))
        buildConfigField("boolean", "USE_DIRECT_KEY", "false")
    }

    // Release signing is optional: only when all four values exist (local.properties or environment) is the APK signed.
    // Otherwise assembleRelease still succeeds and produces an unsigned APK (see README, "Signing a release build").
    fun signingValue(name: String): String? =
        (localProperties.getProperty(name) ?: System.getenv(name))?.takeIf { it.isNotBlank() }
    val releaseStoreFile = signingValue("storeFile")
    val releaseStorePassword = signingValue("storePassword")
    val releaseKeyAlias = signingValue("keyAlias")
    val releaseKeyPassword = signingValue("keyPassword")
    val canSignRelease = listOf(releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword).all { it != null }

    signingConfigs {
        if (canSignRelease) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        debug {
            // JaCoCo is built into AGP (no plugin): `createDebugUnitTestCoverageReport` writes the unit-test coverage report.
            enableUnitTestCoverage = true
            if (useDirectKey && claudeApiKey.isNotBlank()) {
                buildConfigField("String", "CLAUDE_API_KEY", quoted(claudeApiKey))
                buildConfigField("boolean", "USE_DIRECT_KEY", "true")
            }
        }
        release {
            // R8 + resource shrinking ON. Keep rules for the reflective parts are in proguard-rules.pro.
            optimization {
                enable = true
            }
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (canSignRelease) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Exported Room schemas (app/schemas) are test assets for MigrationTestHelper.
    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // Robolectric screenshot tests (roborazzi-screenshots) need the merged resources and themes on the JVM.
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperties["robolectric.pixelCopyRenderMode"] = "hardware" }
        }
    }
}

// Recorded screenshots are committed; testDebugUnitTest compares against them (roborazzi.test.verify in gradle.properties).
roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

// Room: export schema JSON for versioning (and for the report's data-layer chapter).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    // --- AndroidX core / lifecycle / activity ---
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.activity:activity-compose:1.12.0")

    // --- Compose (versions come from the BOM) ---
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    // Needed for Icons.Filled.Error (ReadinessScreen); core icons don't include it.
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    // --- Room (KSP, not kapt: AGP 9 built-in Kotlin does not support kapt) ---
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    // --- Health Connect ---
    implementation("androidx.health.connect:connect-client:1.1.0")

    // --- Cloud AI client (direct calls) ---
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // --- Account (google-signin spec): Firebase Auth holds only the account; no training data is uploaded ---
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services.auth)
    implementation(libs.googleid)

    // --- Tests ---
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    // Test-only additions for the quality-tests spec
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    // JVM screenshot tests (roborazzi-screenshots): Robolectric renders Compose, Roborazzi records/compares PNGs.
    testImplementation(platform("androidx.compose:compose-bom:2026.09.00"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.79.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.79.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-junit-rule:1.79.0")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.room:room-testing:2.8.5")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test:core:1.7.0")
}
