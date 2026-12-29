// Alle Plugins hier laden, damit AGP und Kotlin denselben Classloader teilen.
plugins {
    id("oneos.android.application") apply false
    id("oneos.android.library") apply false
    id("oneos.android.test") apply false
    id("oneos.compose") apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.roborazzi) apply false
}

allprojects {
    tasks.withType<Test>().configureEach {
        // In der CI ist das Log oft die einzige Spur.
        testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
