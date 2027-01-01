plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "de.faunadex"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    defaultConfig {
        applicationId = "de.faunadex"
        minSdk = 26
        targetSdk = 37
        versionCode = 7
        versionName = "2.4.1"
        // Phones are arm64; build the emulator APK with -Pabi=x86.
        ndk { abiFilters += providers.gradleProperty("abi").getOrElse("arm64-v8a") }
    }
    buildFeatures { compose = true }
    androidResources { noCompress += "onnx" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions { optIn.add("androidx.compose.material3.ExperimentalMaterial3Api") }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.onnxruntime)
    testImplementation(libs.junit)
    testImplementation(libs.sqlite.jdbc) // runs the sightings migration on the JVM
}
