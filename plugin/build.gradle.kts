plugins {
    `kotlin-dsl`
    id("com.vanniktech.maven.publish").version(libs.versions.maven.publish)
}

kotlin {
    explicitApi()
}

dependencies {
    implementation(libs.kotlin.gradle.plugin)
    implementation(libs.compose.compiler.gradle.plugin)
    implementation(libs.android.gradle.plugin)
    implementation(libs.compose.gradle.plugin)
    implementation(libs.kotlin.serialization.gradle.plugin)
    implementation(libs.koin.compiler.gradle.plugin)
    implementation(libs.maven.publish.gradle.plugin)
    implementation(libs.dokka.gradle.plugin)
}

gradlePlugin {
    plugins {
        create("anatero") {
            id = "com.anatero"
            implementationClass = "com.anatero.gradle.AnateroSettingsPlugin"
            displayName = "Anatero"
            description = "Repositories, the anatero version catalog, the convention plugins and anatero.local builds, from one line in settings.gradle.kts"
        }
    }
}

fun coordinates(dependency: Provider<MinimalExternalModuleDependency>): String =
    dependency.get().let { "${it.module}:${it.versionConstraint.requiredVersion}" }

val generateVersions by tasks.registering {
    val versions = mapOf(
        "plugin" to project.version.toString(),
        "kotlin" to libs.versions.kotlin.get(),
        "compileSdk" to libs.versions.android.compileSdk.get(),
        "compileSdkMinor" to libs.versions.android.compileSdkMinor.get(),
        "minSdk" to libs.versions.android.minSdk.get(),
        "jvmTarget" to libs.versions.jvmTarget.get(),
    )
    val libraries = mapOf(
        "kotlinTest" to coordinates(libs.kotlin.test),
        "coroutinesCore" to coordinates(libs.kotlinx.coroutines.core),
        "coroutinesTest" to coordinates(libs.kotlinx.coroutines.test),
        "serializationJson" to coordinates(libs.kotlinx.serialization.json),
        "composeRuntime" to coordinates(libs.compose.runtime),
        "composeFoundation" to coordinates(libs.compose.foundation),
        "composeUi" to coordinates(libs.compose.ui.asProvider()),
        "composeComponentsResources" to coordinates(libs.compose.components.resources),
        "lifecycleRuntimeCompose" to coordinates(libs.androidx.lifecycle.runtime.compose),
        "material3" to coordinates(libs.compose.material3),
        "koinCore" to coordinates(libs.koin.core),
        "koinAnnotations" to coordinates(libs.koin.annotations),
        "koinCompose" to coordinates(libs.koin.compose.asProvider()),
        "koinComposeViewModel" to coordinates(libs.koin.compose.viewmodel),
        "mvi" to coordinates(libs.mvi.asProvider()),
    )
    val out = layout.buildDirectory.dir("generated/versions")
    inputs.property("versions", versions)
    inputs.property("libraries", libraries)
    outputs.dir(out)
    doLast {
        val dir = out.get().dir("com/anatero/gradle").asFile
        dir.mkdirs()
        fun write(name: String, values: Map<String, String>) = dir.resolve("$name.kt").writeText(
            buildString {
                appendLine("package com.anatero.gradle")
                appendLine()
                appendLine("internal object $name {")
                values.forEach { (k, v) -> appendLine("    const val $k = \"$v\"") }
                appendLine("}")
            },
        )
        write("AnateroVersions", versions)
        write("AnateroLibraries", libraries)
    }
}

kotlin.sourceSets.main { kotlin.srcDir(generateVersions) }

mavenPublishing {
    coordinates(artifactId = "anatero-gradle-plugin")
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
}

val testRepository = isolated.rootProject.projectDirectory.dir("build/test-repository")

testing {
    suites {
        named<JvmTestSuite>("test") {
            useJUnitJupiter()
            dependencies {
                implementation(gradleTestKit())
            }
            targets.configureEach {
                testTask.configure {
                    dependsOn(":catalog:publishAllPublicationsToTestRepository")
                    systemProperty("anatero.testRepository", testRepository.asFile.absolutePath)
                    systemProperty("anatero.version", project.version.toString())
                    maxHeapSize = "1g"
                }
            }
        }
    }
}
