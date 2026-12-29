plugins {
    id("oneos.android.test")
}

android {
    namespace = "app.oneos.e2e"
    targetProjectPath = ":app"
    // Der Test läuft in einem eigenen Prozess und bedient die App von außen, darum prüft er auch den verkleinerten Bau.
    experimentalProperties["android.experimental.self-instrumenting"] = true

    signingConfigs {
        create("shared") {
            storeFile = rootProject.file("signing/development.jks")
            storePassword = "development"
            keyAlias = "development"
            keyPassword = "development"
        }
    }

    buildTypes {
        create("release") {
            signingConfig = signingConfigs.getByName("shared")
        }
    }
}

androidComponents {
    beforeVariants { it.enable = it.buildType == "release" }
}

dependencies {
    implementation(libs.androidx.test.junit)
    implementation(libs.androidx.test.runner)
    implementation(libs.androidx.test.uiautomator)
    implementation(libs.truth)
}
