plugins {
    id("oneos.android.application")
    id("oneos.compose")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.roborazzi)
}

android {
    namespace = "app.oneos"

    defaultConfig {
        applicationId = "app.oneos"
        val version = providers.gradleProperty("oneos.version").get()
        val (major, minor, patch) = version.split('.').map(String::toInt)
        versionCode = major * 10_000 + minor * 100 + patch
        versionName = version
    }

    buildFeatures {
        buildConfig = true
    }

    androidResources {
        localeFilters += listOf("en", "de")
    }

    signingConfigs {
        // Ohne Release-Keystore signiert der öffentliche Entwicklungs-Keystore, damit Updates installierbar bleiben.
        val releaseStore = providers.environmentVariable("ONEOS_KEYSTORE_FILE").orNull
        create("shared") {
            storeFile = releaseStore?.let(::file) ?: rootProject.file("signing/development.jks")
            storePassword = if (releaseStore == null) "development" else System.getenv("ONEOS_KEYSTORE_PASSWORD")
            keyAlias = if (releaseStore == null) "development" else System.getenv("ONEOS_KEY_ALIAS")
            keyPassword = if (releaseStore == null) "development" else System.getenv("ONEOS_KEY_PASSWORD")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            signingConfig = signingConfigs.getByName("shared")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.graphicsMode", "NATIVE")
    // Zeichnet über die Hardware-Pipeline, sonst fehlen Unschärfe und Lichtbrechung in den Bildern.
    systemProperty("robolectric.pixelCopyRenderMode", "hardware")
    maxHeapSize = "3g"
}

dependencies {
    implementation(project(":core:data"))
    implementation(project(":core:design"))
    implementation(project(":feature:icons"))
    implementation(project(":feature:settings"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.profileinstaller)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.truth)

    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.junit)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    debugImplementation(libs.compose.ui.test.manifest)
}
