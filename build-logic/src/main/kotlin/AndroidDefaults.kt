import com.android.build.api.dsl.CommonExtension
import org.gradle.api.JavaVersion
import org.gradle.api.Project
import org.gradle.api.artifacts.VersionCatalog
import org.gradle.api.artifacts.VersionCatalogsExtension
import org.gradle.api.tasks.testing.Test
import org.gradle.kotlin.dsl.getByType
import org.gradle.kotlin.dsl.withType

internal val Project.catalog: VersionCatalog
    get() = extensions.getByType<VersionCatalogsExtension>().named("libs")

internal fun VersionCatalog.int(name: String): Int = findVersion(name).get().requiredVersion.toInt()

/** Einstellungen, die für App und Bibliotheken gleich sind. */
internal fun Project.configureAndroid(extension: CommonExtension) = with(extension) {
    compileSdk {
        version = release(catalog.int("compileSdk")) { minorApiLevel = catalog.int("compileSdkMinor") }
    }
    defaultConfig.minSdk = catalog.int("minSdk")
    defaultConfig.testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    compileOptions.sourceCompatibility = JavaVersion.VERSION_17
    compileOptions.targetCompatibility = JavaVersion.VERSION_17
    testOptions.unitTests.isIncludeAndroidResources = true
    lint.warningsAsErrors = true
    lint.abortOnError = true
    lint.checkDependencies = false
    // Neue Versionen sind kein Fehler im Code, sonst bricht die CI ohne jede Änderung.
    lint.disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    // „3 von 20 fertig“ zählt nicht, was danach steht, und braucht deshalb keine Pluralform.
    lint.disable += "PluralsCandidate"

    // Robolectric lädt Android selbst nach, aus demselben Spiegel wie in settings.gradle.kts.
    tasks.withType<Test>().configureEach {
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        systemProperty("robolectric.dependency.repo.id", "central-mirror")
    }
}
