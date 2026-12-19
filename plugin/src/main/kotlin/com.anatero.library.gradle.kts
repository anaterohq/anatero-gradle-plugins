import com.android.build.api.variant.KotlinMultiplatformAndroidComponentsExtension
import com.anatero.gradle.AnateroVersions
import com.anatero.gradle.androidNamespace
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    id("com.android.lint")
}

kotlin {
    android {
        compileSdk {
            version = release(AnateroVersions.compileSdk.toInt()) { minorApiLevel = AnateroVersions.compileSdkMinor.toInt() }
        }
        minSdk = AnateroVersions.minSdk.toInt()
        lint {
            error += "NewApi"
            abortOnError = true
        }
        compilerOptions { jvmTarget.set(JvmTarget.fromTarget(AnateroVersions.jvmTarget)) }
    }

    iosArm64()
    iosSimulatorArm64()

    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.fromTarget(AnateroVersions.jvmTarget))
            freeCompilerArgs.add("-Xjdk-release=${AnateroVersions.jvmTarget}")
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs { browser() }

    // Kotlin/JS too, for libraries a React app reaches through a Kotlin/JS bridge. Opt in with anatero.js=true in the
    // library's gradle.properties; one with wasmJsMain code needs a jsMain twin, since Kotlin/JS has no JsAny.
    if (providers.gradleProperty("anatero.js").orNull == "true") js { browser() }

    sourceSets {
        commonTest.dependencies {
            implementation("org.jetbrains.kotlin:kotlin-test:${AnateroVersions.kotlin}")
        }
    }

    compilerOptions {
        freeCompilerArgs.addAll("-opt-in=kotlin.RequiresOptIn", "-Xexpect-actual-classes")
    }
}

extensions.configure<KotlinMultiplatformAndroidComponentsExtension> {
    finalizeDsl { android ->
        if (android.namespace == null) android.namespace = androidNamespace(project.group.toString(), project.path, project.name)
    }
}
