plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val releaseStore = providers.environmentVariable("MIMOSA_SIGNING_STORE_FILE").orNull

android {
    namespace = "dev.nekoium.mimosa"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.nekoium.mimosa"
        minSdk = 29
        targetSdk = 36
        versionCode = 3
        versionName = "0.0.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += "arm64-v8a" }
    }
    signingConfigs {
        create("mimosaRelease") {
            storeFile = releaseStore?.let { file(it) }
            storePassword = providers.environmentVariable("MIMOSA_SIGNING_STORE_PASSWORD").orNull
            keyAlias = providers.environmentVariable("MIMOSA_SIGNING_KEY_ALIAS").orNull
            keyPassword = providers.environmentVariable("MIMOSA_SIGNING_KEY_PASSWORD").orNull
            storeType = "PKCS12"
        }
    }
    buildTypes {
        getByName("release") {
            if (releaseStore != null) signingConfig = signingConfigs.getByName("mimosaRelease")
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    lint { disable += "UnsafeOptInUsageError" }
}
dependencies {
    implementation(files("../.local/downloads/sherpa.aar"))
    implementation(platform("androidx.compose:compose-bom:2025.05.01"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.media3:media3-exoplayer:1.6.1")
    implementation("androidx.media3:media3-ui:1.6.1")
    implementation("androidx.media3:media3-transformer:1.6.1")
    implementation("androidx.media3:media3-effect:1.6.1")
    implementation("org.apache.commons:commons-compress:1.27.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
