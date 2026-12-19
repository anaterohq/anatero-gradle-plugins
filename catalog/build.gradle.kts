plugins {
    `version-catalog`
    id("com.vanniktech.maven.publish").version(libs.versions.maven.publish)
}

catalog {
    versionCatalog {
        from(files("../gradle/libs.versions.toml"))
    }
}

mavenPublishing {
    configure(com.vanniktech.maven.publish.VersionCatalog())
    coordinates(artifactId = "anatero-catalog")
    if (providers.gradleProperty("signingInMemoryKey").isPresent) signAllPublications()
}

publishing {
    repositories {
        maven {
            name = "test"
            url = uri(isolated.rootProject.projectDirectory.dir("build/test-repository"))
        }
    }
}
