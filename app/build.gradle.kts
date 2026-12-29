plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.ridwanlampung1.onemultyads.sample"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.ridwanlampung1.onemultyads.sample"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Only OneMultyAds + basic UI — AdMob, Pangle, UMP, Mediation come transitively!
    implementation(project(":onemultyads"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.google.material)
    implementation(libs.androidx.recyclerview)
}
