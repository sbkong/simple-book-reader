import java.net.URI

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.detekt)
}

// PDFium prebuilt binaries are downloaded once into this folder (not committed).
val pdfiumDir = layout.projectDirectory.dir("src/main/cpp/pdfium")
val pdfiumAbis = mapOf("arm64-v8a" to "arm64")

android {
    namespace = "com.simplebookreader.engine.pdf"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = libs.versions.compileSdkMinor.get().toInt()
        }
    }
    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += pdfiumAbis.keys }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    sourceSets["main"].jniLibs.directories.add(pdfiumDir.dir("jniLibs").asFile.path)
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
    inputs.property("build", build)
    outputs.file(marker)
    doLast {
        target.deleteRecursively()
        abis.forEach { (abi, name) ->
            val archive = File(temporaryDir, "pdfium-$name.tgz")
            val url = "https://github.com/bblanchon/pdfium-binaries/releases/download/chromium%2F$build/pdfium-android-$name.tgz"
            URI(url).toURL().openStream().use { input -> archive.outputStream().use { input.copyTo(it) } }
            val unpacked = File(temporaryDir, name)
            project.copy {
                from(project.tarTree(project.resources.gzip(archive)))
                into(unpacked)
            }
            File(unpacked, "include").copyRecursively(File(target, "include"), overwrite = true)
            File(unpacked, "lib/libpdfium.so").copyTo(File(target, "jniLibs/$abi/libpdfium.so"), overwrite = true)
            File(unpacked, "LICENSE").copyTo(File(target, "LICENSE"), overwrite = true)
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
