import groovy.json.JsonSlurper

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
        versionCode = 6
        versionName = "2.2.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Agora App ID of a project in "Testing mode: APP ID" with Signaling enabled. Can also be typed in the app.
        val appId = (project.findProperty("agoraCallTestAppId") as String?)?.takeIf { it.isNotBlank() } ?: "9ed3f89607dd4df2af33b58423aebd09"
        buildConfigField("String", "AGORA_APP_ID", "\"$appId\"")
        // Token server (token-server/, Cloudflare Worker) that signs Agora tokens. The App Certificate stays there.
        val tokenUrl = (project.findProperty("tokenServerUrl") as String?)?.trim()?.trimEnd('/').orEmpty()
        buildConfigField("String", "TOKEN_SERVER_URL", "\"$tokenUrl\"")
        // Phone OTP (Firebase Authentication). Values come from simplecall/google-services.json, which CI writes from
        // the GOOGLE_SERVICES_JSON secret. No file = no OTP step. (These are client settings, not secrets.)
        val gs = file("google-services.json").takeIf { it.exists() }?.let { JsonSlurper().parse(it) as Map<*, *> }
        val gsProject = gs?.get("project_info") as Map<*, *>?
        val gsClient = (gs?.get("client") as List<*>?)?.map { it as Map<*, *> }?.firstOrNull {
            ((it["client_info"] as Map<*, *>)["android_client_info"] as Map<*, *>)["package_name"] == "com.voiceconnect.simple"
        }
        val fbAppId = (gsClient?.get("client_info") as Map<*, *>?)?.get("mobilesdk_app_id") as String? ?: ""
        val fbKey = ((gsClient?.get("api_key") as List<*>?)?.firstOrNull() as Map<*, *>?)?.get("current_key") as String? ?: ""
        val fbProject = gsProject?.get("project_id") as String? ?: ""
        buildConfigField("String", "FIREBASE_APP_ID", "\"$fbAppId\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"$fbKey\"")
        buildConfigField("String", "FIREBASE_PROJECT_ID", "\"$fbProject\"")
        val abis = (project.findProperty("demoAbis") as String?)?.takeIf { it.isNotBlank() } ?: "arm64-v8a"
        ndk { abiFilters += abis.split(",").map { it.trim() } }
    }

    // One fixed key for sideloaded builds, so each new APK installs over the last one and Firebase can
    // recognise the app (its SHA-1 is registered in the Firebase project). Not the Play Store key.
    signingConfigs {
        create("sideload") {
            storeFile = file("signing/vc-sideload.jks")
            storePassword = "vcsideload"
            keyAlias = "vc"
            keyPassword = "vcsideload"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("sideload")
        }
        release {
            // Small APK: R8 removes unused code and resources. Signed with the fixed sideload key.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("sideload")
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
    // Female profile face check: camera preview + Android's own face detector (no extra ML library).
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.camera.view)
    // Phone OTP login.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    debugImplementation(libs.compose.ui.test.manifest)
}
