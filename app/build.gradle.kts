import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
}

// Where the upload key's settings are kept may be told by the Gradle property simplebookreader.uploadKey
// (in the user's own gradle.properties); otherwise they are in keystore.properties beside gradlew.
val uploadKeyFile = providers.gradleProperty("simplebookreader.uploadKey")
    .map { File(it) }
    .getOrElse(rootProject.file("keystore.properties"))
val uploadKey = uploadKeyFile.takeIf { it.exists() }?.let { file ->
    Properties().apply { file.inputStream().use(::load) }
}

android {
    namespace = "com.irochi.simplebookreader.app"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    defaultConfig {
        // Chosen by the owner on 2026-12-08. It can never change once the app is in the store.
        // Code packages use the same name.
        applicationId = "com.irochi.simplebookreader"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 1
        versionName = "1.0.0"
        // Tests on a device start the app as Hilt's test application, so each can bring its own storage.
        testInstrumentationRunner = "com.irochi.simplebookreader.app.HiltTestRunner"
        ndk { abiFilters += "arm64-v8a" }
    }
    buildFeatures { compose = true }
    // The app's languages are listed for the system, so its language can be chosen apart from the device's.
    androidResources { generateLocaleConfig = true }
    signingConfigs {
        // The upload key is the owner's and is never committed, nor are its settings (see uploadKeyFile).
        if (uploadKey != null) {
            create("upload") {
                // The key file is named from where the settings file is, unless its path is whole.
                storeFile = uploadKeyFile.absoluteFile.parentFile.resolve(uploadKey.getProperty("storeFile"))
                storePassword = uploadKey.getProperty("storePassword")
                keyAlias = uploadKey.getProperty("keyAlias")
                keyPassword = uploadKey.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        debug {
            enableUnitTestCoverage = true
            // The virtual tablet the tests run on is an x86 machine. The release stays ARM only.
            ndk { abiFilters += "x86_64" }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Without the upload key the release is signed with the debug key, which only serves
            // to try it on a device: Google Play refuses it.
            signingConfig = signingConfigs.findByName("upload") ?: signingConfigs.getByName("debug")
        }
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
        // Screen tests run on the PC with Robolectric and need the app's resources.
        unitTests.isIncludeAndroidResources = true
        unitTests.all { it.useJUnitPlatform() }
    }
    compileOptions {
        // Readium needs java.time and friends on minSdk 26.
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors.set(true) }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":engine-pdf"))
    implementation(project(":engine-epub"))
    implementation(project(":engine-ink"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.fragment)
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    // Hilt 2.61 reads Kotlin metadata only up to 2.4.0. Giving its processors the reader that
    // matches our Kotlin is the fix the Dagger project documents; drop it once Hilt catches up.
    ksp(libs.kotlin.metadata.jvm)
    annotationProcessor(libs.kotlin.metadata.jvm)
    implementation(libs.androidx.hilt.viewmodel.compose)
    testImplementation(libs.hilt.android.testing)
    kspTest(libs.hilt.compiler)
    kspTest(libs.kotlin.metadata.jvm)
    testAnnotationProcessor(libs.kotlin.metadata.jvm)
    androidTestImplementation(libs.hilt.android.testing)
    kspAndroidTest(libs.hilt.compiler)
    kspAndroidTest(libs.kotlin.metadata.jvm)
    androidTestAnnotationProcessor(libs.kotlin.metadata.jvm)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.junit4)
    testRuntimeOnly(libs.junit.vintage.engine)
    testImplementation(libs.androidx.test.core)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}

// Robolectric loads app classes through its own class loader; JaCoCo only counts them with this.
tasks.withType<Test>().configureEach {
    doFirst {
        extensions.findByType<JacocoTaskExtension>()?.apply {
            isIncludeNoLocationClasses = true
            excludes = listOf("jdk.internal.*")
        }
    }
}
