plugins {
    id("oneos.android.application")
    id("oneos.compose")
}

android {
    namespace = "app.oneos"

    defaultConfig {
        applicationId = "app.oneos"
        versionCode = providers.gradleProperty("oneos.versionCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("oneos.versionName").orNull ?: "1.0.0"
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

dependencies {
    implementation(project(":device"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)

    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestImplementation(libs.truth)
}
