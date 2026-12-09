plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.detekt)
}

android {
    namespace = "com.irochi.simplebookreader.data"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // The storage tests are written once and run twice: on the PC, where Robolectric stands in for
    // the device, and on a real or virtual device. Migration tests read the exported database schemas.
    listOf("test", "androidTest").forEach { name ->
        sourceSets.getByName(name).kotlin.directories.add("$projectDir/src/sharedTest/kotlin")
        sourceSets.getByName(name).assets.directories.add("$projectDir/schemas")
    }
    buildTypes {
        debug { enableUnitTestCoverage = true }
    }
    testOptions {
        // A virtual tablet that Gradle downloads, starts and stops by itself:
        // gradlew tabletDebugAndroidTest runs the device tests with no tablet connected.
        managedDevices {
            localDevices {
                create("tablet") {
                    device = "Pixel Tablet"
                    apiLevel = libs.versions.virtualTabletApi.get().toInt()
                    systemImageSource = "aosp-atd"
                    testedAbi = "x86_64"
                }
            }
        }
        // The tests need the app's files and the schemas, as on a device.
        unitTests.isIncludeAndroidResources = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors.set(true) }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    implementation(project(":domain"))
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.runner)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.room.testing)
}

// Robolectric loads classes through its own class loader; JaCoCo only counts them with this.
tasks.withType<Test>().configureEach {
    doFirst {
        extensions.findByType<JacocoTaskExtension>()?.apply {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}
