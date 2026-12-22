# anatero-gradle-plugins

[![Maven Central](https://img.shields.io/maven-central/v/com.anatero.gradle/anatero-gradle-plugin?label=Maven%20Central)](https://central.sonatype.com/artifact/com.anatero.gradle/anatero-gradle-plugin)
[![CI](https://github.com/anaterohq/anatero-gradle-plugins/actions/workflows/ci.yml/badge.svg)](https://github.com/anaterohq/anatero-gradle-plugins/actions/workflows/ci.yml)
[![Kotlin](https://img.shields.io/badge/dynamic/toml?url=https://raw.githubusercontent.com/anaterohq/anatero-gradle-plugins/main/gradle/libs.versions.toml&query=%24.versions.kotlin&label=Kotlin&logo=kotlin&color=7F52FF)](https://kotlinlang.org)
[![License](https://img.shields.io/badge/license-Apache%202.0-blue)](LICENSE)

The Gradle side of the Anatero libraries: convention plugins and the version catalog (`com.anatero.gradle:anatero-gradle-plugin` and `com.anatero.gradle:anatero-catalog`).

## Why it exists

Every KMP project repeats the same build setup: five targets, the Android library plugin, Compose, JVM target, versions. Agents copy and drift it in every project. These plugins hold it once, so a module's build file only says what's special about it.

## Install

```kotlin
// settings.gradle.kts
pluginManagement {
    repositories {
        maven("https://maven.anatero.com") {
            content { includeGroupAndSubgroups("com.anatero") }
            allowInsecureContinueWhenDisabled = true // Maven Central is the backup when it's down (Gradle 9.3 or later)
        }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("com.anatero") version "2.5.0-3"
}
```

That is the only version a project holds. The plugin is on Anatero's Maven repository, not the Gradle Plugin Portal, so `pluginManagement` lists it for Gradle to find `com.anatero` itself, and Google for the Android Gradle plugin it brings.

### If maven.anatero.com is down

Gradle asks the next repository only when one says it doesn't have a file. When one is down, it fails the build, unless that repository has `allowInsecureContinueWhenDisabled`. `com.anatero` sets it on Anatero's repository, so Maven Central takes over for every version released there too. The `pluginManagement` entry above needs its own line, because Gradle reads it to find `com.anatero` in the first place. Set it to `false` and the plugin leaves it.

Gradle calls the setting insecure because someone else could own the same group in the next repository. `com.anatero` on Maven Central is Anatero's.

What it can't cover: a version that is only on maven.anatero.com, and a repository that answers for a library and then fails on its jar, since Gradle takes a library from one repository only. Files already in Gradle's cache keep working.

## Use

| Plugin id | Where | What it does |
|---|---|---|
| `com.anatero` | `settings.gradle.kts` | Adds Anatero's Maven repository (`https://maven.anatero.com`, only for `com.anatero`), Google and Maven Central to the dependency repositories, and those and the Gradle Plugin Portal to the plugin repositories, only where missing: Anatero's before Maven Central, with Maven Central as its backup, and the others after the project's own (it never removes or forbids a repository the project declares, and adds no other: a project that wants `mavenLocal()` declares it), creates the `anatero` version catalog at its own version, puts the plugins below on every module's classpath, and includes each build listed in `anatero.local` |
| `com.anatero.library` | module | Kotlin Multiplatform on android, iosArm64, iosSimulatorArm64, jvm and wasmJs (and js with `anatero.js=true` in `gradle.properties`, for libraries a React app reaches through Kotlin/JS), with the Android namespace from the group and the project path |
| `com.anatero.compose` | module | `com.anatero.library` plus Compose runtime and ui, all a Compose library needs; it adds foundation, resources or Material 3 itself when it uses them |
| `com.anatero.library-publish` | module | `explicitApi()`, ABI validation (the public API is written to `api/` with `updateKotlinAbi`, and `check` fails when it changes without that file), a sources jar and a Dokka javadoc jar for every platform artifact, a full POM, and signed publishing to Maven Central (`publishToMavenCentral`) |
| `com.anatero.koin` | module | Koin with annotations and the Koin compiler plugin |
| `com.anatero.serialization` | module | KotlinX Serialization, JSON included |
| `com.anatero.service` | module, under `services/` | `com.anatero.library` with Koin, Serialization and coroutines |
| `com.anatero.feature` | module, under `features/` | `com.anatero.compose` with Compose foundation, resources and Material 3, Koin, lifecycle, coroutines and `com.anatero.kmp:mvi` |
| `com.anatero.app` | `apps/<app>/composeApp` | `com.anatero.feature` with Serialization and a static `ComposeApp` framework for iOS |

Module plugins take no version: `com.anatero` already put them on the classpath.

```kotlin
plugins {
    id("com.anatero.feature")
}
```

### Local checkouts

To build against a library you're changing, list its checkout in `anatero.local`, relative to the project: in the project's `local.properties` or `gradle.properties`, or in `~/.gradle/gradle.properties` to use it in every project:

```properties
anatero.local=../my-library
```

Several paths are separated by commas. Each path becomes an `includeBuild`, so Gradle uses the local copy instead of the published one. A path that isn't a Gradle build (no `settings.gradle.kts` or `settings.gradle`) fails the build with its name.

### Android namespace

`com.anatero.library` sets the Android namespace from the module's group and its project path, once the module's build file has run: group `com.example` and project `:features:notes` give `com.example.features.notes`, and `:nav3-browser` gives `com.example.nav3.browser`. Each part is lowercased, and a `-` splits it. A namespace that isn't a valid package fails the build with the reason: set `group` in `gradle.properties`, or set `namespace` in the module to choose your own. `com.anatero.compose` puts the `Res` class in `<namespace>.resources`.

### Versions

The plugin's version fixes the versions of the Kotlin, Compose Multiplatform, Android Gradle and Koin compiler plugins (Kotlin 2.5.0 here): `com.anatero` puts them on the build's classpath. Modules apply them without a version, as `kotlin("jvm")` or `id("org.jetbrains.kotlin.plugin.serialization")`; a module that writes `kotlin("jvm") version "x"` fails, since the plugin is already on the classpath at the version `com.anatero` brings. To move to a newer Kotlin, move to the `com.anatero` version built with it. The `anatero` catalog lists these plugins without a version too, so `alias(anatero.plugins.kotlin.multiplatform)` works the same way.

Still to come: `com.anatero.layout`.

## Code rules

The code rules every Anatero project and library follows, as Konsist checks, are `com.anatero.kmp:konsist-rules`, in [anaterohq/anatero-konsist-rules](https://github.com/anaterohq/anatero-konsist-rules).

## Contribute

```bash
./gradlew publishToMavenLocal
```

See [CONTRIBUTING.md](CONTRIBUTING.md).

## Release

Set `version` in `version.properties`, such as `2.5.0-3`, merge, then push the tag `v<version>`. A tag that differs from `version` stops the release. The `release` workflow publishes the plugin and the catalog at that version to `https://maven.anatero.com`, signed. A released version never changes: a fix is a new version.

Maven Central is a second step, started by a person when the month's quota allows it: `gh workflow run release.yml --ref v<version>`. It sends the files maven.anatero.com has, and builds nothing.

The repo's `release` environment holds the secrets: `ORG_GPG_KEY` (the armored private key) and `ORG_GPG_PASSPHRASE` sign the files, and `CENTRAL_USERNAME` and `CENTRAL_PASSWORD` (a Central Portal user token for the `com.anatero` namespace) are for Maven Central only. maven.anatero.com needs none: it takes GitHub's own token for the job, from the repos it lists (`deploy/maven/` in Anatero's platform).

A library repo releases the same way, through `.github/actions/maven` here, pinned to a commit.
