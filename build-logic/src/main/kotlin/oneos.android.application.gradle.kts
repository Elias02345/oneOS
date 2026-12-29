plugins {
    id("com.android.application")
}

android {
    configureAndroid(this)
    defaultConfig.targetSdk = catalog.int("targetSdk")
}
