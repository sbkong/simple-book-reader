plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.pitest) apply false
    alias(libs.plugins.cpd)
}

// Gate: duplication (PMD CPD) over every module's production Kotlin.
cpd {
    language = "kotlin"
    minimumTokenCount = 50
    toolVersion = libs.versions.pmd.get()
}
tasks.named<de.aaschmid.gradle.plugins.cpd.Cpd>("cpdCheck") {
    source = files(subprojects.map { it.file("src/main/kotlin") }).asFileTree
}
