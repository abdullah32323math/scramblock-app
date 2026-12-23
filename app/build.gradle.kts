plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The permanent signing key, when the build machine has it. Never stored in this repository.
val releaseKeyFile: File? = System.getenv("SCRAMBLOCK_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

android {
    // To rename the app, change app_name in res/values/strings.xml.
    // The applicationId below only needs to change if you publish under a new id.
    namespace = "com.scramblock.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.scramblock.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 11
        versionName = "1.0"
    }

    signingConfigs {
        if (releaseKeyFile != null) {
            create("release") {
                storeFile = releaseKeyFile
                storePassword = System.getenv("SCRAMBLOCK_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SCRAMBLOCK_KEY_ALIAS")
                keyPassword = System.getenv("SCRAMBLOCK_KEY_PASSWORD")
                storeType = "pkcs12"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Signed with the permanent release key when the build machine provides it (GitHub secrets).
            // Without it, the APK gets a temporary key and must be re-signed with the permanent key before release.
            signingConfig = if (releaseKeyFile != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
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
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
