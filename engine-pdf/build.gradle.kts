import java.net.URI
import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.detekt)
}

// PDFium prebuilt binaries are downloaded once into this folder (not committed).
val pdfiumDir = layout.projectDirectory.dir("src/main/cpp/pdfium")
// Only 64-bit ARM is shipped: Google Play hides the app from 32-bit-only devices. The x86 build is
// for the virtual tablet the tests run on; the app leaves it out of the release.
val pdfiumAbis = mapOf("arm64-v8a" to "arm64", "x86_64" to "x64")
val pdfiumSha256 = mapOf(
    "arm64" to libs.versions.pdfiumArm64Sha256.get(),
    "x64" to libs.versions.pdfiumX64Sha256.get(),
)

android {
    namespace = "com.irochi.simplebookreader.engine.pdf"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += pdfiumAbis.keys }
        consumerProguardFiles("consumer-rules.pro")
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    sourceSets["main"].jniLibs.directories.add(pdfiumDir.dir("jniLibs").asFile.path)
    // The licence texts that come with the binaries go into the app, which shows them.
    sourceSets["main"].assets.directories.add(pdfiumDir.dir("assets").asFile.path)
    buildTypes {
        // These tests run on a device only, so that is where their coverage is measured.
        debug { enableAndroidTestCoverage = true }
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

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

val fetchPdfium by tasks.registering {
    val build = libs.versions.pdfiumBuild.get()
    val target = pdfiumDir.asFile
    val marker = File(target, "BUILD-$build")
    val abis = pdfiumAbis
    val expectedSha256 = pdfiumSha256
    inputs.property("build", build)
    inputs.property("sha256", expectedSha256)
    // Raised whenever what is unpacked changes, so the folder is filled again.
    inputs.property("unpacked", "binaries, headers and licence texts")
    outputs.file(marker)
    doLast {
        target.deleteRecursively()
        abis.forEach { (abi, name) ->
            val archive = File(temporaryDir, "pdfium-$name.tgz")
            val url = "https://github.com/bblanchon/pdfium-binaries/releases/download/chromium%2F$build/pdfium-android-$name.tgz"
            URI(url).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
            val actual = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
                .joinToString("") { "%02x".format(it) }
            if (actual != expectedSha256.getValue(name)) {
                archive.delete()
                throw GradleException("PDFium download for $name failed its integrity check: got $actual")
            }
            val unpacked = File(temporaryDir, name)
            project.copy {
                from(project.tarTree(project.resources.gzip(archive)))
                into(unpacked)
            }
            File(unpacked, "include").copyRecursively(File(target, "include"), overwrite = true)
            File(unpacked, "lib/libpdfium.so").copyTo(File(target, "jniLibs/$abi/libpdfium.so"), overwrite = true)
            File(unpacked, "LICENSE").copyTo(File(target, "LICENSE"), overwrite = true)
            val texts = File(target, "assets/licenses/pdfium")
            File(unpacked, "LICENSE").copyTo(File(texts, "pdfium-binaries.txt"), overwrite = true)
            File(unpacked, "licenses").copyRecursively(texts, overwrite = true)
        }
        marker.writeText(build)
    }
}
tasks.named("preBuild") { dependsOn(fetchPdfium) }

dependencies {
    implementation(project(":domain"))
    implementation(libs.kotlinx.coroutines.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.kotlinx.coroutines.test)
}
