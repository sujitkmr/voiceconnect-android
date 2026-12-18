plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// VoiceConnect 1-to-1: one screen, no login. Both phones see each other and either can call.
// Each install gets a random ID; Agora Signaling carries presence and call messages, Agora Voice carries audio.
android {
    namespace = "com.voiceconnect.simple"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "com.voiceconnect.simple"
        minSdk = 26
        targetSdk = 36
        versionCode = 5
        versionName = "2.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Agora App ID of a project in "Testing mode: APP ID" with Signaling enabled. Can also be typed in the app.
        val appId = (project.findProperty("agoraCallTestAppId") as String?)?.takeIf { it.isNotBlank() } ?: "9ed3f89607dd4df2af33b58423aebd09"
        buildConfigField("String", "AGORA_APP_ID", "\"$appId\"")
        // Token server (token-server/, Cloudflare Worker) that signs Agora tokens. The App Certificate stays there.
        val tokenUrl = (project.findProperty("tokenServerUrl") as String?)?.trim()?.trimEnd('/').orEmpty()
        buildConfigField("String", "TOKEN_SERVER_URL", "\"$tokenUrl\"")
        val abis = (project.findProperty("demoAbis") as String?)?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
        ndk { abiFilters += abis.split(",").map { it.trim() } }
    }

    buildTypes {
        release {
            // Small APK: R8 removes unused code and resources. Signed with the debug key for sideloading.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        // Both Agora SDKs ship this shared library.
        jniLibs.pickFirsts += "**/libaosl.so"
    }
}

dependencies {
    implementation(project(":core"))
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
