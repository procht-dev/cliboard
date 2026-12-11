import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.cliboard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cliboard.app"
        minSdk = 30
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-phase1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "ACCESSIBILITY_ENGINE_ENABLED", "false")
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"play\"")
        }
        create("foss") {
            dimension = "distribution"
            applicationIdSuffix = ".foss"
            versionNameSuffix = "-foss"
            buildConfigField("boolean", "ACCESSIBILITY_ENGINE_ENABLED", "true")
            buildConfigField("String", "DISTRIBUTION_CHANNEL", "\"foss\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)

    // Local-only image loader (no coil-network-* dependency)
    implementation(libs.coil.compose)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // Unit testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.room.testing)
    testImplementation(libs.androidx.work.testing)

    // Instrumented testing
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.work.testing)
}

/**
 * Policy & privacy gate:
 * Fails the build if the merged Play flavor manifest declares INTERNET or
 * BIND_ACCESSIBILITY_SERVICE (including via transitive dependencies).
 */
tasks.register("verifyPlayManifestPermissions") {
    group = "verification"
    description = "Asserts merged Play manifest contains zero INTERNET and zero Accessibility permissions."
    dependsOn("processPlayDebugManifest")

    doLast {
        val manifestFile = layout.buildDirectory
            .file("intermediates/merged_manifests/playDebug/processPlayDebugManifest/AndroidManifest.xml")
            .get()
            .asFile
        if (!manifestFile.exists()) {
            throw GradleException("Merged Play manifest not found at: ${manifestFile.absolutePath}")
        }
        val xml = manifestFile.readText()
        val forbidden = listOf(
            "android.permission.INTERNET",
            "android.permission.BIND_ACCESSIBILITY_SERVICE"
        )
        val violations = forbidden.filter { xml.contains(it) }
        if (violations.isNotEmpty()) {
            throw GradleException(
                "Play manifest policy violation! Forbidden permissions found: ${violations.joinToString(", ")}"
            )
        }
        logger.lifecycle("PASS: Merged Play manifest verified clean (no INTERNET, no BIND_ACCESSIBILITY_SERVICE).")
    }
}
