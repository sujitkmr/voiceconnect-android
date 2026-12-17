plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.voiceconnect.app"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.voiceconnect.app"
        minSdk = 26
        // Google Play requires new apps and updates to target API 36 (Android 16) from 31 Aug 2026.
        targetSdk = 36
        versionCode = 11
        versionName = "1.5.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }

        buildConfigField("String", "PRIVACY_POLICY_URL", "\"https://voiceconnect.example/privacy\"")
        buildConfigField("String", "TERMS_URL", "\"https://voiceconnect.example/terms\"")
        buildConfigField("String", "DELETE_ACCOUNT_URL", "\"https://voiceconnect.example/delete-account\"")
        buildConfigField("String", "SUPPORT_EMAIL", "\"support@voiceconnect.example\"")
        // Firebase Cloud Messaging for incoming-call push. Set with -PfirebaseAppId=... etc. (CI reads repository variables).
        // Empty = no push: calls ring only while the app is open.
        fun prop(name: String) = (project.findProperty(name) as String?).orEmpty()
        buildConfigField("String", "FIREBASE_APP_ID", "\"${prop("firebaseAppId")}\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"${prop("firebaseApiKey")}\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"${prop("firebaseProjectId")}\"")
        buildConfigField("String", "FIREBASE_SENDER_ID", "\"${prop("firebaseSenderId")}\"")
        // Turn on only after enrolment in Play's user choice billing programme for India is approved.
        buildConfigField("boolean", "USER_CHOICE_BILLING_ENABLED", "false")
    }

    flavorDimensions += "backend"
    productFlavors {
        create("demo") {
            dimension = "backend"
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            buildConfigField("boolean", "DEMO_BACKEND", "true")
            buildConfigField("String", "DEMO_OTP_HINT", "\"123456\"")
            buildConfigField("String", "API_BASE_URL", "\"https://localhost.invalid/\"")
            // Test-only Voice test screen (Profile > Voice test): two phones talk over Agora with no server.
            // Agora App IDs aren't secret; the certificate is, and never goes in the app.
            val agoraTestAppId = (project.findProperty("agoraTestAppId") as String?)?.takeIf { it.isNotBlank() } ?: "9ed3f89607dd4df2af33b58423aebd09"
            buildConfigField("String", "AGORA_TEST_APP_ID", "\"$agoraTestAppId\"")
            // Phones are arm64; the emulator test passes -PdemoAbis=x86_64. One ABI keeps the APK small.
            val demoAbis = (project.findProperty("demoAbis") as String?)?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
            ndk { abiFilters += demoAbis.split(",").map { it.trim() } }
        }
        create("prod") {
            dimension = "backend"
            buildConfigField("boolean", "DEMO_BACKEND", "false")
            buildConfigField("String", "DEMO_OTP_HINT", "\"\"")
            buildConfigField("String", "AGORA_TEST_APP_ID", "\"\"")
            // Set with -PapiBaseUrl=https://<your-server>/v1/ (CI reads the API_BASE_URL repository variable).
            val apiBaseUrl = (project.findProperty("apiBaseUrl") as String?)?.takeIf { it.isNotBlank() } ?: "https://api.voiceconnect.example/v1/"
            buildConfigField("String", "API_BASE_URL", "\"$apiBaseUrl\"")
            // Voice SDK ships native code; phones only, no emulator ABIs, to keep the download small.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.paging.runtime)
    implementation(libs.androidx.paging.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.play.billing.ktx)
    implementation(libs.play.services.auth)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.agora.voice)
    debugImplementation(libs.okhttp.logging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
