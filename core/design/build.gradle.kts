plugins {
    id("oneos.android.library")
    id("oneos.compose")
}

android {
    namespace = "app.oneos.design"
}

dependencies {
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.backdrop)
    implementation(libs.kyant.shapes)
}
