plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    id("maven-publish")
}

android {
    namespace = "com.afeddigital.trustid"
    compileSdk = 34

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

configurations.all {
    resolutionStrategy {
        force("androidx.camera:camera-core:1.3.1")
        force("androidx.camera:camera-camera2:1.3.1")
        force("androidx.camera:camera-lifecycle:1.3.1")
        force("androidx.camera:camera-view:1.3.1")
        force("androidx.camera:camera-video:1.3.1")
    }
}

dependencies {
    api(project(":trustid-sdk-core"))
    api(project(":trustid-sdk-camera"))
    api(project(":trustid-sdk-ml"))
    api(project(":trustid-sdk-ui"))
    
    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)
    implementation(libs.timber)

    testImplementation(libs.junit)
}
