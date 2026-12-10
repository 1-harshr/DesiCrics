import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidMultiplatformLibrary)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

/*
 * Signing in with a phone number and a texted code. Off for now, since real SMS in India needs the Firebase
 * Blaze plan; signin.phone=true in local.properties brings it back, e.g. to use the console's test numbers.
 */
val phoneSignIn = localProperties.getProperty("signin.phone")?.toBoolean() ?: false

val generateSignInConfig by tasks.registering {
    // A local rather than the script's own value, which the configuration cache can't store.
    val phone = phoneSignIn
    val outputDir = layout.buildDirectory.dir("generated/signInConfig/kotlin")
    inputs.property("phoneSignIn", phone)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().file("com/harsh/desicrics/auth/SignInConfig.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package com.harsh.desicrics.auth
            |
            |// Generated from local.properties by app/shared/build.gradle.kts; don't edit.
            |/** Which ways of signing in this build offers besides Google and Apple. */
            |object SignInConfig {
            |    const val PHONE = $phone
            |}
            |""".trimMargin(),
        )
    }
}

kotlin {
    android {
       namespace = "com.harsh.desicrics.app.shared"
       compileSdk = libs.versions.android.compileSdk.get().toInt()
       minSdk = libs.versions.android.minSdk.get().toInt()
       compilerOptions {
           jvmTarget = JvmTarget.JVM_17
       }
       androidResources {
           enable = true
       }
       withHostTest {
           isIncludeAndroidResources = true
       }
       withDeviceTestBuilder {
           sourceSetTreeName = "test"
       }.configure {
           instrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
       }
    }
    sourceSets {
        androidMain.dependencies {
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.compose.uiTooling)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.ktor.clientOkhttp)
            implementation(libs.koin.android)
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.playServicesAuth)
            implementation(libs.googleid)
            implementation(libs.androidx.core.ktx)
            implementation(project.dependencies.platform(libs.firebase.bom))
            implementation(libs.firebase.messaging)
        }
        commonMain {
            kotlin.srcDir(generateSignInConfig)
        }
        commonMain.dependencies {
            api(project(":core"))
            implementation(project(":app:designsystem"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.compose.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodelCompose)
            implementation(libs.androidx.lifecycle.runtimeCompose)
            implementation(libs.navigation3.ui)
            implementation(libs.qrose)
            implementation(libs.androidx.lifecycle.viewmodelNavigation3)

            implementation(project.dependencies.platform(libs.koin.bom))
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.composeViewmodel)

            implementation(libs.ktor.clientCore)
            implementation(libs.ktor.clientContentNegotiation)
            implementation(libs.ktor.clientLogging)
            implementation(libs.ktor.clientAuth)
            implementation(libs.ktor.clientWebsockets)
            implementation(libs.ktor.serializationKotlinxJson)

            implementation(libs.gitlive.firebase.auth)
            implementation(libs.gitlive.firebase.storage)

            implementation(libs.coil.compose)
            implementation(libs.coil.networkKtor)
            implementation(libs.kermit)
            implementation(libs.multiplatformSettings)
            implementation(libs.multiplatformSettings.coroutines)
        }
        // Screenshot tests: Robolectric draws real screens on the JVM, Roborazzi saves them as PNGs.
        getByName("androidHostTest").dependencies {
            implementation(libs.junit)
            implementation(libs.robolectric)
            implementation(libs.roborazzi)
            implementation(libs.roborazzi.compose)
            implementation(libs.androidx.compose.uiTestJunit4)
            implementation(libs.androidx.compose.uiTestManifest)
            implementation(libs.androidx.activity.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.turbine)
            implementation(libs.koin.test)
            implementation(libs.ktor.clientMock)
        }
        getByName("androidDeviceTest").dependencies {
            implementation(libs.androidx.testRunner)
        }
    }
}

compose.resources {
    packageOfResClass = "com.harsh.desicrics.resources"
}

dependencies {
    androidRuntimeClasspath(libs.compose.uiTooling)
}