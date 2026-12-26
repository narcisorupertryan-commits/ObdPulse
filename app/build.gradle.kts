plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.example.obdpulse"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.obdpulse"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "2.10.0"
        manifestPlaceholders["appLabel"] = "OBD Pulse"
    }

    flavorDimensions += "mode"
    productFlavors {
        create("full") {
            dimension = "mode"
            buildConfigField("boolean", "MOCK_ONLY", "false")
        }
        // Separate demo app: simulated data only, no Bluetooth permissions.
        create("mock") {
            dimension = "mode"
            applicationIdSuffix = ".mock"
            versionNameSuffix = "-mock"
            buildConfigField("boolean", "MOCK_ONLY", "true")
            manifestPlaceholders["appLabel"] = "OBD Pulse Mock"
        }
    }

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("release.keystore")
            storePassword = (project.findProperty("obdpulse.storePassword") as String?) ?: "obdpulse"
            keyAlias = (project.findProperty("obdpulse.keyAlias") as String?) ?: "obdpulse"
            keyPassword = (project.findProperty("obdpulse.keyPassword") as String?) ?: "obdpulse"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
