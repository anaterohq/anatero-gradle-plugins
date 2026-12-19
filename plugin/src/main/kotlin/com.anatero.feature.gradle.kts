import com.anatero.gradle.AnateroLibraries

plugins {
    id("com.anatero.compose")
    id("com.anatero.koin")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(AnateroLibraries.composeFoundation)
            implementation(AnateroLibraries.composeComponentsResources)
            implementation(AnateroLibraries.material3)
            implementation(AnateroLibraries.koinCompose)
            implementation(AnateroLibraries.koinComposeViewModel)
            implementation(AnateroLibraries.lifecycleRuntimeCompose)
            implementation(AnateroLibraries.coroutinesCore)
            implementation(AnateroLibraries.mvi)
        }
        commonTest.dependencies {
            implementation(AnateroLibraries.coroutinesTest)
        }
    }
}
