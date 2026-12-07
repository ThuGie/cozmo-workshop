plugins {
    id("com.android.application") version "8.10.1"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}
android {
    namespace = "workshop.cozmo.arcade"
    compileSdk = 35
    defaultConfig {
        applicationId = "workshop.cozmo.arcade"
        minSdk = 29
        targetSdk = 35
        testInstrumentationRunner = "workshop.cozmo.arcade.TransportInstrumentation"
        versionCode = 36
        versionName = "0.3.33"
    }
    signingConfigs.getByName("debug") {
        providers.environmentVariable("WORKSHOP_DEBUG_KEYSTORE").orNull?.let { path ->
            storeFile=file(path)
            storePassword="android"
            keyAlias="androiddebugkey"
            keyPassword="android"
        }
    }
    buildTypes {
        getByName("release") {
            isDebuggable=false
            // Native perception and local-model runtimes use JNI/reflection.
            // Keep shrinking off until their complete consumer rules are verified.
            isMinifyEnabled=false
        }
    }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { jniLibs.pickFirsts += "**/libc++_shared.so" }
}
dependencies {
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    implementation("com.google.zxing:core:3.4.1")
    implementation("com.google.mediapipe:tasks-vision:1.2.3")
    implementation("org.opencv:opencv:4.10.0")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.8.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.material3:material3:1.3.2")
    testImplementation("junit:junit:4.13.2")
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
