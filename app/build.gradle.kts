plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.subaruflugle.wchat"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.subaruflugle.wchat"
        minSdk = 24
        targetSdk = 34
        versionCode = (System.getenv("WCHAT_VERSION_CODE") ?: "1").toInt()
        versionName = "1.2.0"
        ndk {
            abiFilters += "armeabi-v7a"
        }
    }

    // No secrets in the source: the passwords come from a Gradle property or the
    // environment. The workflow passes them in one place, so moving them to repo
    // secrets is a one-line change there.
    val storePass = (project.findProperty("WCHAT_STORE_PASSWORD") as String?)
        ?: System.getenv("WCHAT_STORE_PASSWORD")
    val keyPass = (project.findProperty("WCHAT_KEY_PASSWORD") as String?)
        ?: System.getenv("WCHAT_KEY_PASSWORD")
        ?: storePass

    signingConfigs {
        create("release") {
            storeFile = rootProject.file("keystore/wchat.jks")
            storePassword = storePass
            keyAlias = "wchat"
            keyPassword = keyPass
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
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
        buildConfig = true
    }
}

dependencies {
    implementation(files("libs/wabridge.aar"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("com.google.zxing:core:3.5.3")
}
