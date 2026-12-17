plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Light test app: two phones find each other and talk over Agora, with no server.
// Each install gets a UUID; Agora Signaling (RTM) carries "who is online" and the call invite; Agora RTC carries the voice.
android {
    namespace = "com.voiceconnect.calltest"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.voiceconnect.calltest"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.6.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Agora App ID of a project in "Testing mode: APP ID" with Signaling enabled. Can also be typed in the app.
        val appId = (project.findProperty("agoraCallTestAppId") as String?)?.takeIf { it.isNotBlank() } ?: "9ed3f89607dd4df2af33b58423aebd09"
        buildConfigField("String", "AGORA_APP_ID", "\"$appId\"")
        val abis = (project.findProperty("demoAbis") as String?)?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
        ndk { abiFilters += abis.split(",").map { it.trim() } }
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
        // Both Agora SDKs ship this shared library.
        jniLibs.pickFirsts += "**/libaosl.so"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.agora.voice)
    implementation(libs.agora.rtm)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
