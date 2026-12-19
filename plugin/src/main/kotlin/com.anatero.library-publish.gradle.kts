plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.dokka")
    id("com.vanniktech.maven.publish")
}

kotlin {
    explicitApi()

    // The public API is written to api/ and committed: `check` fails on any change to it that the update task has
    // not written, so a pull request shows every API change as a diff, and a break can't reach a release unnoticed.
    @OptIn(org.jetbrains.kotlin.gradle.dsl.abi.ExperimentalAbiValidation::class)
    abiValidation {}
}

private val repo: Provider<String> = providers.gradleProperty("anatero.repo").orElse(isolated.rootProject.name)

// Maven Central (`./gradlew publishToMavenCentral`, run by the release workflow on a tag). With Dokka applied, the
// javadoc jar is Dokka's, and every platform artifact gets its sources jar.
mavenPublishing {
    publishToMavenCentral(automaticRelease = true)
    // Central needs every artifact signed. A release passes the key as ORG_GRADLE_PROJECT_signingInMemoryKey (with
    // ...KeyId and ...KeyPassword), and the Central token as ORG_GRADLE_PROJECT_mavenCentralUsername and ...Password.
    // Without a key, publishToMavenLocal still works, unsigned.
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
    pom {
        name.set(project.name)
        description.set(providers.gradleProperty("anatero.description").orElse(project.name))
        url.set(repo.map { "https://github.com/anaterohq/$it" })
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("Apache-2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("anatero")
                name.set("Anatero")
                url.set("https://anatero.com")
            }
        }
        scm {
            url.set(repo.map { "https://github.com/anaterohq/$it" })
            connection.set(repo.map { "scm:git:https://github.com/anaterohq/$it.git" })
            developerConnection.set(repo.map { "scm:git:ssh://git@github.com/anaterohq/$it.git" })
        }
    }
}

