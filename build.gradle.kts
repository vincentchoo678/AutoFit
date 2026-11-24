// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    // google-signin spec: reads app/google-services.json (Firebase Auth).
    alias(libs.plugins.google.services) apply false
    // JVM screenshot tests (roborazzi-screenshots spec); test-only.
    id("io.github.takahirom.roborazzi") version "1.79.0" apply false
}
