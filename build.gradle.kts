// Top-level build file where you can add configuration options common to all sub-projects/modules.

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
}

val publishGroup = providers.gradleProperty("group")
    .orElse(providers.gradleProperty("GROUP"))
    .orElse(providers.environmentVariable("GROUP"))
    .orElse("com.github.ridwanlampung1.OneMultyAds")
val publishVersion = providers.gradleProperty("version")
    .orElse(providers.gradleProperty("VERSION"))
    .orElse(providers.environmentVariable("VERSION"))
    .orElse("2.0.0")

subprojects {
    group = publishGroup.get()
    version = publishVersion.get()
}
