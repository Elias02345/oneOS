plugins {
    id("oneos.android.library")
}

android {
    namespace = "app.oneos.device"
}

dependencies {
    api(project(":core:model"))
    api(project(":engine:generation"))
    api(project(":engine:pack"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.kotlinx.coroutines.android)
}
