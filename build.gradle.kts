// Top-level build file where you can add configuration options common to all sub-projects/modules.

import org.gradle.api.publish.tasks.GenerateModuleMetadata

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

val publishVersion = providers.gradleProperty("version")
    .orElse(providers.gradleProperty("VERSION"))
    .orElse(providers.environmentVariable("VERSION"))
    .orElse("2.0.1")

subprojects {
    group = "com.github.ridwanlampung1.OneMultyAds"
    version = publishVersion.get()

    tasks.withType<GenerateModuleMetadata>().configureEach {
        enabled = false
    }
}
