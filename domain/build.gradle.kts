plugins {
    alias(libs.plugins.kotlin.jvm)
    jacoco
    alias(libs.plugins.detekt)
    alias(libs.plugins.pitest)
}

kotlin {
    jvmToolchain(21)
    compilerOptions { allWarningsAsErrors.set(true) }
}

dependencies {
    api(libs.kotlinx.coroutines.core)
    // Only the JSON tree types are used, to read and write the annotation files other readers exchange.
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
    testImplementation(libs.konsist)
}

tasks.test {
    useJUnitPlatform()
    finalizedBy(tasks.jacocoTestReport)
}
tasks.jacocoTestReport {
    dependsOn(tasks.test)
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

detekt {
    buildUponDefaultConfig = true
    config.setFrom(rootProject.file("config/detekt/detekt.yml"))
}

pitest {
    pitestVersion.set(libs.versions.pitest.get())
    junit5PluginVersion.set(libs.versions.pitestJunit5.get())
    targetClasses.set(setOf("com.irochi.simplebookreader.domain.*"))
    excludedTestClasses.set(setOf("com.irochi.simplebookreader.domain.ArchitectureTest"))
    avoidCallsTo.set(setOf("kotlin.jvm.internal", "kotlinx.coroutines"))
    excludedMethods.set(setOf("component*", "copy", "copy\$default", "equals", "hashCode", "toString"))
    mutationThreshold.set(70)
    outputFormats.set(setOf("XML", "HTML"))
    timestampedReports.set(false)
}
