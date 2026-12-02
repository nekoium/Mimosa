plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
val releaseStore = providers.environmentVariable("MIMOSA_SIGNING_STORE_FILE").orNull

// Full flavor: model files come from -PmimosaModelDir, MIMOSA_MODEL_DIR, or .local/models/<model>.
val modelName = "sherpa-onnx-qwen3-asr-0.6B-int8-2026-03-25"
val bundledModelAssets = layout.buildDirectory.dir("generated/bundledModel")
val bundledModelFiles = mapOf(
    "conv_frontend.onnx" to 44148281L, "decoder.int8.onnx" to 755914231L, "encoder.int8.onnx" to 182491662L,
    "tokenizer/merges.txt" to 1671853L, "tokenizer/tokenizer_config.json" to 12487L, "tokenizer/vocab.json" to 2776833L,
)
val prepareBundledModel = tasks.register("prepareBundledModel") {
    val source = (providers.gradleProperty("mimosaModelDir").orNull ?: providers.environmentVariable("MIMOSA_MODEL_DIR").orNull)
        ?.let { File(it) } ?: rootProject.file(".local/models/$modelName")
    val target = bundledModelAssets.map { it.dir(modelName) }
    inputs.files(bundledModelFiles.keys.map { File(source, it) }).withPropertyName("modelFiles")
    outputs.dir(bundledModelAssets)
    doLast {
        for ((path, bytes) in bundledModelFiles) {
            val file = File(source, path)
            if (!file.isFile || file.length() != bytes) throw GradleException("Model file missing or wrong size: $path (looked in $source)")
        }
        val out = target.get().asFile
        out.deleteRecursively()
        for (path in bundledModelFiles.keys) File(source, path).copyTo(File(out, path))
    }
}
tasks.configureEach {
    if ("Full" in name && (name.startsWith("merge") && name.endsWith("Assets") || name.contains("Lint", ignoreCase = true))) dependsOn(prepareBundledModel)
}

android {
    namespace = "dev.nekoium.mimosa"
    compileSdk = 36
    defaultConfig {
        applicationId = "dev.nekoium.mimosa"
        minSdk = 29
        targetSdk = 36
        versionCode = 2
        versionName = "0.0.2"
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
    flavorDimensions += "model"
    productFlavors {
        create("slim") { dimension = "model"; buildConfigField("boolean", "BUNDLED_MODEL", "false") }
        create("full") { dimension = "model"; buildConfigField("boolean", "BUNDLED_MODEL", "true") }
    }
    // Bundled model files stay uncompressed so Android reads them straight from the APK.
    androidResources { noCompress += listOf("onnx", "json", "txt") }
    sourceSets.getByName("full").assets.srcDir(bundledModelAssets)
    buildFeatures { compose = true; buildConfig = true }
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
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
}
