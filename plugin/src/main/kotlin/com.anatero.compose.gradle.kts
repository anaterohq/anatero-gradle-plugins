import com.anatero.gradle.AnateroLibraries
import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension

plugins {
    id("com.anatero.library")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

kotlin {
    android { androidResources.enable = true }

    sourceSets {
        commonMain.dependencies {
            implementation(AnateroLibraries.composeRuntime)
            implementation(AnateroLibraries.composeFoundation)
            implementation(AnateroLibraries.composeUi)
            implementation(AnateroLibraries.composeComponentsResources)
            implementation(AnateroLibraries.material3)
        }
    }
}

extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
    finalizeDsl { android ->
        if (compose.resources.packageOfResClass.isEmpty()) compose.resources.packageOfResClass = "${android.namespace}.resources"
    }
}
