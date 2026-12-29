// Alle Plugins hier laden, damit AGP und Kotlin denselben Classloader teilen.
plugins {
    id("oneos.android.application") apply false
    id("oneos.android.library") apply false
    id("oneos.compose") apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
