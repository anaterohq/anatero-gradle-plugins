package com.anatero.gradle

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.artifacts.dsl.RepositoryHandler
import org.gradle.api.artifacts.repositories.MavenArtifactRepository
import org.gradle.api.initialization.Settings
import org.gradle.util.GradleVersion
import java.io.File
import java.io.StringReader
import java.net.URI
import java.util.Properties

/**
 * The Anatero Gradle plugin, `com.anatero`, applied once in `settings.gradle.kts`.
 *
 * It adds Anatero's Maven repository (only for `com.anatero`), Google and Maven Central to the repositories of
 * `dependencyResolutionManagement`, and those and the Gradle Plugin Portal to the ones of `pluginManagement`, each only
 * when the project doesn't already declare it. It never removes or forbids a repository the project declares, and adds
 * no other: a project that wants `mavenLocal()` declares it itself.
 *
 * Anatero's repository is asked before Maven Central, and Maven Central is its backup: when ours is down, Gradle goes
 * on to the next one. The others go after the ones the project declares.
 *
 * It also creates the `anatero` version catalog at the plugin's own version, puts the `com.anatero.*` convention
 * plugins on every module's classpath, and includes each build listed in `anatero.local` (a Gradle property, or a key
 * in `local.properties`), so a local checkout of a library replaces the published one.
 */
public class AnateroSettingsPlugin : Plugin<Settings> {

    override fun apply(settings: Settings) {
        val catalogs = settings.dependencyResolutionManagement.versionCatalogs
        if (catalogs.findByName(CATALOG) == null) {
            catalogs.create(CATALOG) { from("$CATALOG_MODULE:${AnateroVersions.plugin}") }
        }

        settings.gradle.settingsEvaluated {
            pluginManagement.repositories.addMissing(withPluginPortal = true)
            dependencyResolutionManagement.repositories.addMissing(withPluginPortal = false)
        }

        localBuilds(settings).forEach { settings.includeBuild(it) }
    }

    private fun RepositoryHandler.addMissing(withPluginPortal: Boolean) {
        val urls = withType(MavenArtifactRepository::class.java).map { it.url.toString().trimEnd('/') }.toMutableSet()
        fun add(create: RepositoryHandler.() -> MavenArtifactRepository) {
            val repository = create()
            if (!urls.add(repository.url.toString().trimEnd('/'))) remove(repository)
        }
        if (ANATERO_MAVEN !in urls) addAnatero()
        add { google() }
        add { mavenCentral() }
        if (withPluginPortal) add { gradlePluginPortal() as MavenArtifactRepository }
        withBackup()
    }

    /** Before Maven Central, and before the Plugin Portal, which serves Maven Central's files too. */
    private fun RepositoryHandler.addAnatero() {
        val central = indexOfFirst { it is MavenArtifactRepository && it.url.host in CENTRAL_HOSTS }
        val repository = maven {
            url = URI(ANATERO_MAVEN)
            content { includeGroupAndSubgroups("com.anatero") }
        }
        if (central >= 0) {
            remove(repository)
            add(central, repository)
        }
    }

    /**
     * Without this, a repository that is down fails the build even when the next one has the file. Gradle calls it
     * insecure because someone else could own the group in that next repository; `com.anatero` is ours on Maven Central.
     * A project that sets it itself keeps its own value. Gradle has it since 9.3.
     */
    private fun RepositoryHandler.withBackup() {
        if (GradleVersion.current() < GradleVersion.version("9.3")) return
        withType(MavenArtifactRepository::class.java)
            .filter { it.url.toString().trimEnd('/') == ANATERO_MAVEN }
            .forEach { it.allowInsecureContinueWhenDisabled.convention(true) }
    }

    private fun localBuilds(settings: Settings): List<File> {
        val value = settings.providers.gradleProperty(LOCAL).orNull ?: localProperties(settings)?.getProperty(LOCAL)
        return value.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }.map { path ->
            val dir = settings.rootDir.resolve(path).canonicalFile
            val isBuild = dir.resolve("settings.gradle.kts").isFile || dir.resolve("settings.gradle").isFile
            if (!isBuild) {
                throw GradleException(
                    "$LOCAL lists $path, but $dir has no settings.gradle.kts or settings.gradle. " +
                        "Check the path, or remove it from $LOCAL.",
                )
            }
            dir
        }
    }

    private fun localProperties(settings: Settings): Properties? =
        settings.providers.fileContents(settings.layout.rootDirectory.file("local.properties")).asText.orNull
            ?.let { text -> Properties().apply { load(StringReader(text)) } }

    private companion object {
        const val CATALOG = "anatero"
        const val CATALOG_MODULE = "com.anatero.gradle:anatero-catalog"
        const val LOCAL = "anatero.local"
        const val ANATERO_MAVEN = "https://maven.anatero.com"
        val CENTRAL_HOSTS = setOf("repo.maven.apache.org", "repo1.maven.org", "plugins.gradle.org")
    }
}
