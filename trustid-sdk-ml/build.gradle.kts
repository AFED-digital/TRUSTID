plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.afeddigital.trustid.ml"
    compileSdk = 36

    defaultConfig {
        minSdk = 23
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("proguard-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

}

dependencies {
    implementation(project(":trustid-sdk-core"))

    implementation(libs.kotlin.stdlib)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.core.ktx)

    implementation(libs.tensorflow.lite)
    implementation(libs.tensorflow.lite.gpu)
    implementation(libs.tensorflow.lite.support)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.mlkit.face.detection)

    implementation(libs.timber)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
    // Note: kotlinx-coroutines-play-services wasn't in catalog, adding it or keeping hardcoded if strict
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
}

dependencies {
    implementation("org.tensorflow:tensorflow-lite-support-api:0.4.4")
    implementation("org.tensorflow:tensorflow-lite-metadata:0.4.4")
}
