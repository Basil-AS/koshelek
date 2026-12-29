import com.github.jk1.license.filter.SpdxLicenseBundleNormalizer
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.license.report)
}

val signingStoreFile = providers.environmentVariable("ANDROID_SIGNING_KEYSTORE_PATH").orNull
val signingStorePassword = providers.environmentVariable("ANDROID_SIGNING_STORE_PASSWORD").orNull
val signingKeyAlias = providers.environmentVariable("ANDROID_SIGNING_KEY_ALIAS").orNull
val signingKeyPassword = providers.environmentVariable("ANDROID_SIGNING_KEY_PASSWORD").orNull
val ciDebugSigningStoreFile = providers.environmentVariable("ANDROID_CI_DEBUG_KEYSTORE_PATH").orNull
val hasCiDebugSigning = !ciDebugSigningStoreFile.isNullOrBlank()
val hasReleaseSigning = listOf(signingStoreFile, signingStorePassword, signingKeyAlias, signingKeyPassword)
    .all { !it.isNullOrBlank() }
val releaseVersion = Properties().apply {
    rootProject.file("version.properties").inputStream().use { load(it) }
}
val appVersionName = requireNotNull(releaseVersion.getProperty("versionName"))
val appVersionCode = requireNotNull(releaseVersion.getProperty("versionCode").toIntOrNull())
require(appVersionName.matches(Regex("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[0-9A-Za-z.-]+)?"))) {
    "versionName must be a semantic version"
}
require(appVersionCode in 1..2_100_000_000) { "versionCode is outside Android's supported range" }

android {
    namespace = "app.koshelek"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "app.koshelek"
        minSdk = 29
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    signingConfigs {
        create("ciDebug") {
            if (hasCiDebugSigning) {
                storeFile = file(ciDebugSigningStoreFile!!)
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
                storeType = "PKCS12"
            }
        }
        create("release") {
            if (hasReleaseSigning) {
                storeFile = file(signingStoreFile!!)
                storePassword = signingStorePassword
                keyAlias = signingKeyAlias
                keyPassword = signingKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasCiDebugSigning) signingConfig = signingConfigs.getByName("ciDebug")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)
    ksp(libs.androidx.room.compiler)

    testImplementation(kotlin("test-junit"))
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

val appRuntimeClasspaths = setOf("debugRuntimeClasspath", "releaseRuntimeClasspath")

dependencyLocking {
    lockMode = LockMode.STRICT
}

configurations.matching { it.name in appRuntimeClasspaths }.configureEach {
    resolutionStrategy.activateDependencyLocking()
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

licenseReport {
    configurations = appRuntimeClasspaths.toTypedArray()
    filters = arrayOf(SpdxLicenseBundleNormalizer())
    allowedLicensesFile = rootProject.file("gradle/allowed-licenses.json")
}
