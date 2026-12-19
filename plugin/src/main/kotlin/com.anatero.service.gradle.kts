import com.anatero.gradle.AnateroLibraries

plugins {
    id("com.anatero.library")
    id("com.anatero.serialization")
    id("com.anatero.koin")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(AnateroLibraries.coroutinesCore)
        }
        commonTest.dependencies {
            implementation(AnateroLibraries.coroutinesTest)
        }
    }
}
