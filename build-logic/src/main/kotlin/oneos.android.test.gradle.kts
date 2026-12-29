plugins {
    id("com.android.test")
}

android {
    configureAndroid(this)
    defaultConfig.targetSdk = catalog.int("targetSdk")
}
