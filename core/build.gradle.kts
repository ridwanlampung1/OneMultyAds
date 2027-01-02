plugins {
    alias(libs.plugins.android.library)
    `maven-publish`
}

android {
    namespace = "com.ridwanlampung1.onemultyads"
    compileSdk = 37

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    publishing {
        singleVariant("release") {
            withSourcesJar()
        }
    }
}

dependencies {
    // Exposed transitively via api() so consuming apps don't need to declare AdMob/UMP SDKs
    api(libs.google.ads.identifier)
    api(libs.google.ads.mobile.sdk)
    api(libs.google.user.messaging.platform)

    // Internal UI & image loader dependencies
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.google.material)
    implementation(libs.glide)

    // Unit Testing
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

afterEvaluate {
    publishing {
        publications {
            register<MavenPublication>("release") {
                groupId = project.group.toString()
                artifactId = "core"
                version = project.version.toString()

                from(components["release"])
            }
        }
    }
}
