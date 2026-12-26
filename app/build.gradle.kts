plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "vn.bankmoneyspeaker"
    // AndroidX mới (Compose BOM 2026.12, Navigation 2.10) yêu cầu compileSdk >= 37.1.
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "vn.bankmoneyspeaker"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Module SMS được tách thành product flavor để bật/tắt khi build:
    //  - full: có SmsBroadcastReceiver + quyền RECEIVE_SMS (phân phối ngoài Google Play / nội bộ).
    //  - play: KHÔNG có quyền SMS, chỉ dùng Notification (phù hợp chính sách Google Play).
    flavorDimensions += "distribution"
    productFlavors {
        create("full") {
            dimension = "distribution"
            buildConfigField("boolean", "SMS_FEATURE", "true")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "SMS_FEATURE", "false")
        }
    }

    buildTypes {
        debug {
            // Tài khoản admin tạm để thử đăng nhập (chỉ bản debug; xem docs/DEV_ACCOUNT.md). Bản release không có.
            buildConfigField("String", "DEV_ACCOUNT_PHONE", "\"0900000001\"")
            buildConfigField("String", "DEV_ACCOUNT_PASSWORD", "\"LoaAdmin2026\"")
        }
        release {
            buildConfigField("String", "DEV_ACCOUNT_PHONE", "\"\"")
            buildConfigField("String", "DEV_ACCOUNT_PASSWORD", "\"\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Ký bằng debug key để có thể cài thử APK release. Khi phát hành thật hãy dùng keystore riêng.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.zxing.core)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
