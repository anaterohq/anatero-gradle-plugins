import com.anatero.gradle.AnateroLibraries

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(AnateroLibraries.serializationJson)
        }
    }
}
