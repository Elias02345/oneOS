import com.android.build.api.dsl.CommonExtension

plugins {
    id("org.jetbrains.kotlin.plugin.compose")
}

extensions.getByName<CommonExtension>("android").buildFeatures.compose = true

dependencies {
    val bom = platform(catalog.findLibrary("compose-bom").get())
    add("implementation", bom)
    add("testImplementation", bom)
    add("androidTestImplementation", bom)
    add("implementation", catalog.findLibrary("compose-foundation").get())
    add("implementation", catalog.findLibrary("compose-ui").get())
}
