import com.anatero.gradle.AnateroLibraries
import org.koin.compiler.plugin.KoinGradleExtension

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("io.insert-koin.compiler.plugin")
}

kotlin {
    sourceSets {
        commonMain.dependencies {
            implementation(AnateroLibraries.koinCore)
            api(AnateroLibraries.koinAnnotations)
        }
    }
}

extensions.configure<KoinGradleExtension> {
    userLogs.set(true)
    debugLogs.set(false)
    compileSafety.set(false)
}
