package com.anatero.gradle

import org.gradle.testkit.runner.BuildResult
import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File
import java.util.Properties

internal class AnateroSettingsPluginTest {

    @TempDir
    lateinit var dir: File

    private val project get() = dir.resolve("project")

    @Test
    fun `the catalog resolves and the plugin adds only the public repositories, with no token`() {
        settings(include = listOf(":app"), extra = REPOSITORY_REPORT)
        write(
            "app/build.gradle.kts",
            """
            plugins {
                id("org.jetbrains.kotlin.jvm")
            }

            dependencies {
                implementation(anatero.kotlinx.coroutines.core)
            }

            println("catalog " + anatero.kotlinx.coroutines.core.get().module)
            """,
        )

        val result = run(listOf("help"), environment = mapOf("GITHUB_ACTOR" to "someone", "GITHUB_TOKEN" to "not-a-token"))

        assertTrue("catalog org.jetbrains.kotlinx:kotlinx-coroutines-core" in result.output, result.output)
        val plugins = repositories(result, "plugin")
        val dependencies = repositories(result, "dependency")
        assertEquals(listOf(ANATERO_MAVEN, GOOGLE, MAVEN_CENTRAL, PLUGIN_PORTAL), plugins)
        assertEquals(listOf(testRepository().toURI().toString().trimEnd('/'), ANATERO_MAVEN, GOOGLE, MAVEN_CENTRAL), dependencies)
        (plugins + dependencies).forEach { url ->
            assertFalse("maven.pkg.github.com" in url, url)
            assertFalse(".m2" in url, url)
        }
        assertFalse("not-a-token" in result.output, result.output)
    }

    @Test
    fun `a module that gives Kotlin a version of its own fails`() {
        settings(include = listOf(":app"))
        write("app/build.gradle.kts", "plugins {\n    kotlin(\"jvm\") version \"2.0.0\"\n}\n")

        val result = runner(listOf("help")).buildAndFail()

        assertTrue("already on the classpath" in result.output, result.output)
    }

    @Test
    fun `a module applies the plugins through the catalog aliases, with no version`() {
        settings(include = listOf(":shared"))
        write(
            "shared/build.gradle.kts",
            """
            plugins {
                alias(anatero.plugins.kotlin.multiplatform)
                alias(anatero.plugins.kotlin.serialization)
            }

            kotlin { jvm() }

            println("applied " + plugins.hasPlugin("org.jetbrains.kotlin.multiplatform") + " " + plugins.hasPlugin("org.jetbrains.kotlin.plugin.serialization"))
            """,
        )

        val result = run(listOf("help"))

        assertTrue("applied true true" in result.output, result.output)
    }

    @Test
    fun `a repository the project declares is kept, not added twice, and Anatero's comes before Maven Central`() {
        write(
            "settings.gradle.kts",
            """
            pluginManagement {
                repositories {
                    mavenCentral()
                }
            }

            plugins {
                id("com.anatero")
            }

            dependencyResolutionManagement {
                repositories {
                    maven(url = uri("${testRepository().invariantPath()}"))
                    mavenCentral()
                    mavenLocal()
                }
            }

            rootProject.name = "sample"
            $REPOSITORY_REPORT
            """,
        )

        val result = run(listOf("help"))

        assertEquals(listOf(ANATERO_MAVEN, MAVEN_CENTRAL, GOOGLE, PLUGIN_PORTAL), repositories(result, "plugin"))
        val dependencies = repositories(result, "dependency")
        assertEquals(5, dependencies.size, dependencies.toString())
        assertEquals(listOf(ANATERO_MAVEN, MAVEN_CENTRAL), dependencies.subList(1, 3))
        assertTrue(dependencies[3].endsWith(".m2/repository"), dependencies.toString())
        assertEquals(GOOGLE, dependencies[4])
    }

    @Test
    fun `Maven Central is the backup when Anatero's repository is down, unless the project says no`() {
        val report = """
            gradle.settingsEvaluated {
                (pluginManagement.repositories + dependencyResolutionManagement.repositories)
                    .filterIsInstance<MavenArtifactRepository>()
                    .forEach { println("backup " + it.url + " " + it.allowInsecureContinueWhenDisabled.get()) }
            }
        """.trimIndent()
        fun backups(result: BuildResult) = result.output.lines().filter { it.startsWith("backup ") && ANATERO_MAVEN in it }

        settings(extra = report)
        assertEquals(List(2) { "backup $ANATERO_MAVEN true" }, backups(run(listOf("help"))))

        settings(
            extra = """
            dependencyResolutionManagement.repositories.maven {
                url = uri("$ANATERO_MAVEN")
                allowInsecureContinueWhenDisabled = false
            }
            """.trimIndent() + "\n" + report,
        )
        assertEquals(listOf("backup $ANATERO_MAVEN true", "backup $ANATERO_MAVEN false"), backups(run(listOf("help"))))
    }

    @Test
    fun `anatero local includes each build it lists, from local properties`() {
        dir.resolve("my-library").apply { mkdirs() }.resolve("settings.gradle.kts").writeText("rootProject.name = \"my-library\"\n")
        settings()
        write("local.properties", "anatero.local=../my-library\n")

        val result = run(listOf(":my-library:help"))

        assertTrue("BUILD SUCCESSFUL" in result.output, result.output)
    }

    @Test
    fun `anatero local with a path that is not a build fails and names it`() {
        settings()

        val result = runner(listOf("help", "-Panatero.local=../missing")).buildAndFail()

        assertTrue(
            "anatero.local lists ../missing, but ${dir.resolve("missing").canonicalPath} has no settings.gradle.kts or settings.gradle." in result.output,
            result.output,
        )
    }

    @Test
    fun `the convention plugins configure, with namespaces from the group and the project path`() {
        val sdk = androidSdk()
        assumeTrue(sdk != null, "No Android SDK: set ANDROID_HOME, or sdk.dir in local.properties")
        settings(include = listOf(":lib", ":ui-kit", ":features:notes", ":services:notes", ":apps:demo:composeApp"))
        write("local.properties", "sdk.dir=${sdk!!.invariantPath()}\n")
        write("gradle.properties", "group=com.example\nandroid.useAndroidX=true\n")
        write(
            "lib/build.gradle.kts",
            """
            plugins {
                id("com.anatero.library")
                id("com.anatero.library-publish")
            }

            group = "com.example.late"
            $NAMESPACE_REPORT
            """,
        )
        write("ui-kit/build.gradle.kts", "plugins {\n    id(\"com.anatero.compose\")\n}\n$NAMESPACE_REPORT$RES_REPORT$DEPENDENCY_REPORT")
        write("features/notes/build.gradle.kts", "plugins {\n    id(\"com.anatero.feature\")\n}\n$NAMESPACE_REPORT$RES_REPORT$DEPENDENCY_REPORT")
        write("services/notes/build.gradle.kts", "plugins {\n    id(\"com.anatero.service\")\n}\n$NAMESPACE_REPORT")
        write("apps/demo/composeApp/build.gradle.kts", "plugins {\n    id(\"com.anatero.app\")\n}\n$NAMESPACE_REPORT")

        val result = run(listOf("help"))

        val namespaces = report(result, "namespace")
        assertEquals(
            mapOf(
                ":lib" to "com.example.late.lib",
                ":ui-kit" to "com.example.ui.kit",
                ":features:notes" to "com.example.features.notes",
                ":services:notes" to "com.example.services.notes",
                ":apps:demo:composeApp" to "com.example.apps.demo.composeapp",
            ),
            namespaces,
        )
        assertEquals(
            mapOf(
                ":ui-kit" to "com.example.ui.kit.resources",
                ":features:notes" to "com.example.features.notes.resources",
            ),
            report(result, "res"),
        )
        val compose = listOf(AnateroLibraries.composeRuntime, AnateroLibraries.composeUi)
        val screens = listOf(AnateroLibraries.composeFoundation, AnateroLibraries.composeComponentsResources, AnateroLibraries.material3)
        fun dependencies(path: String) =
            result.output.lines().filter { it.startsWith("dependency $path ") }.map { it.substringAfter("dependency $path ") }
        val uiKit = dependencies(":ui-kit")
        compose.forEach { assertEquals(1, uiKit.count { dependency -> dependency == it }, ":ui-kit $it in $uiKit") }
        screens.forEach { assertTrue(it !in uiKit, ":ui-kit must not get $it, a library publishes what it uses: $uiKit") }
        val notes = dependencies(":features:notes")
        (compose + screens).forEach { assertEquals(1, notes.count { dependency -> dependency == it }, ":features:notes $it in $notes") }

        val reused = run(listOf("help"))
        assertTrue("Reusing configuration cache." in reused.output, reused.output)
    }

    private fun settings(include: List<String> = emptyList(), extra: String = "") {
        write(
            "settings.gradle.kts",
            """
            plugins {
                id("com.anatero")
            }

            dependencyResolutionManagement {
                repositories {
                    maven(url = uri("${testRepository().invariantPath()}"))
                }
            }

            rootProject.name = "sample"
            ${include.joinToString("\n") { "include(\"$it\")" }}
            $extra
            """,
        )
    }

    private fun write(path: String, text: String) {
        project.resolve(path).apply { parentFile.mkdirs() }.writeText(text.trimIndent() + "\n")
    }

    private fun runner(arguments: List<String>, environment: Map<String, String> = emptyMap()): GradleRunner =
        GradleRunner.create()
            .withProjectDir(project)
            .withPluginClasspath()
            .withEnvironment(System.getenv() + environment)
            .withArguments(arguments + listOf("--configuration-cache", "--stacktrace"))
            .forwardOutput()

    private fun run(arguments: List<String>, environment: Map<String, String> = emptyMap()): BuildResult =
        runner(arguments, environment).build()

    private fun repositories(result: BuildResult, kind: String): List<String> =
        result.output.lines().filter { it.startsWith("$kind repository ") }.map { it.substringAfter("$kind repository ").trimEnd('/') }

    private fun report(result: BuildResult, kind: String): Map<String, String> =
        result.output.lines().filter { it.startsWith("$kind :") }
            .associate { line -> line.split(' ').let { it[1] to it[2] } }

    private fun testRepository(): File = File(System.getProperty("anatero.testRepository"))

    private fun androidSdk(): File? {
        val fromEnvironment = System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT")
        val fromLocalProperties = File("../local.properties").takeIf { it.isFile }?.let { file ->
            Properties().apply { file.reader().use(::load) }.getProperty("sdk.dir")
        }
        return (fromEnvironment ?: fromLocalProperties)?.let(::File)?.takeIf { it.isDirectory }
    }

    private fun File.invariantPath(): String = absolutePath.replace('\\', '/')

    private companion object {
        const val ANATERO_MAVEN = "https://maven.anatero.com"
        const val GOOGLE = "https://dl.google.com/dl/android/maven2"
        const val MAVEN_CENTRAL = "https://repo.maven.apache.org/maven2"
        const val PLUGIN_PORTAL = "https://plugins.gradle.org/m2"

        val DEPENDENCY_REPORT = """
            afterEvaluate {
                configurations.getByName("commonMainImplementation").dependencies.forEach {
                    println("dependency " + project.path + " " + it.group + ":" + it.name + ":" + it.version)
                }
            }
        """.trimIndent() + "\n"

        val REPOSITORY_REPORT = """
            gradle.settingsEvaluated {
                pluginManagement.repositories.withType<MavenArtifactRepository>().forEach { println("plugin repository " + it.url) }
                dependencyResolutionManagement.repositories.withType<MavenArtifactRepository>().forEach { println("dependency repository " + it.url) }
            }
        """.trimIndent()

        val NAMESPACE_REPORT = """

            extensions.configure<com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension> {
                finalizeDsl { println("namespace " + project.path + " " + it.namespace) }
            }

        """.trimIndent() + "\n"

        val RES_REPORT = """
            extensions.configure<com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension> {
                finalizeDsl { println("res " + project.path + " " + compose.resources.packageOfResClass) }
            }
        """.trimIndent() + "\n"
    }
}
