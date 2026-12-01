import com.github.jk1.license.filter.SpdxLicenseBundleNormalizer

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.license.report)
}

android {
    namespace = "app.koshelek"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "app.koshelek"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
}

val appRuntimeClasspaths = setOf("debugRuntimeClasspath", "releaseRuntimeClasspath")

dependencyLocking {
    lockMode = LockMode.STRICT
}

configurations.matching { it.name in appRuntimeClasspaths }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

licenseReport {
    configurations = appRuntimeClasspaths.toTypedArray()
    filters = arrayOf(SpdxLicenseBundleNormalizer())
    allowedLicensesFile = rootProject.file("gradle/allowed-licenses.json")
}
