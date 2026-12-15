plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// CI passes -PciBuildNumber=<run number> so every build gets its own, ever-increasing
// version — makes it obvious which APK on the phone is actually newest.
val ciBuildNumber = (project.findProperty("ciBuildNumber") as String?)?.toIntOrNull() ?: 0

android {
    namespace = "com.ando.launcher"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ando.launcher"
        minSdk = 26
        targetSdk = 34
        versionCode = if (ciBuildNumber > 0) ciBuildNumber else 1
        versionName = if (ciBuildNumber > 0) "1.0.$ciBuildNumber" else "1.0-dev"
    }

    // Two versions from one code base:
    //  - full: everything (screen reading for the lock screen and the dock over apps, SMS and
    //    call log, self-update from this project's releases); installed by hand.
    //  - play: for the Play Store. No internet permission at all (nothing can leave the phone),
    //    no screen reading, SMS, call log, all-files access or self-update: only notification
    //    access and the usual permission dialogs. Its own id, so both can sit on one phone.
    flavorDimensions += "dist"
    productFlavors {
        create("full") {
            dimension = "dist"
            buildConfigField("boolean", "PLAY", "false")
        }
        create("play") {
            dimension = "dist"
            applicationIdSuffix = ".play"
            versionNameSuffix = "-play"
            buildConfigField("boolean", "PLAY", "true")
        }
    }

    // One fixed signing key, kept in the repository, so every build carries the same
    // signature and a new APK installs over the old one — which is what lets the app update
    // itself. The key is public (this repository is), which is acceptable here because the
    // app only ever fetches updates from this project's own releases.
    val stableKeystore = file("ando-signing.jks")
    signingConfigs {
        create("stable") {
            storeFile = stableKeystore
            storePassword = "ando-release"
            keyAlias = "ando"
            keyPassword = "ando-release"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("stable")
        }
        // The phone gets the release build: optimised and shrunk by R8, so the UI runs smoothly
        // (a debug build runs Compose unoptimised and stutters). Same key, so it updates in place.
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("stable")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
    implementation("androidx.activity:activity-compose:1.9.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
}
