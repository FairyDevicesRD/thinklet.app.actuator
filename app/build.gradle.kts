import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.ksp)
}

val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        load(rootProject.file("local.properties").inputStream())
    }
}

android {
    namespace = "ai.fd.thinklet.app.actuator"
    compileSdk = 36

    defaultConfig {
        applicationId = "ai.fd.thinklet.app.actuator"
        minSdk = 27
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Mimi API認証情報をBuildConfigに追加
        buildConfigField(
            "String",
            "MIMI_APPLICATION_ID",
            "\"${localProperties.getProperty("MIMI_APPLICATION_ID", "")}\""
        )
        buildConfigField(
            "String",
            "MIMI_CLIENT_ID",
            "\"${localProperties.getProperty("MIMI_CLIENT_ID", "")}\""
        )
        buildConfigField(
            "String",
            "MIMI_CLIENT_SECRET",
            "\"${localProperties.getProperty("MIMI_CLIENT_SECRET", "")}\""
        )
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    kotlinOptions {
        jvmTarget = "11"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    // MCP Kotlin SDK
    implementation(libs.mcp.kotlin.sdk)
    // Ktor Server (Androidで動くCIOエンジンを使用)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)
    implementation(libs.ktor.server.sse)
    implementation(libs.ktor.serialization.kotlinx.json)
    // Ktor Client (mimi APIクライアント用)
    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.cio)
    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)
    // THINKLET向けのSDKを追加
    implementation(thinkletLibs.sdk.audio)
    // Mimi Client Kotlin SDK
    implementation(libs.mimi.client.engine.ktor)
    implementation(libs.mimi.client.service.token)
    implementation(libs.mimi.client.service.nict.tts)
    // Hilt
    implementation(libs.hilt.android)
    ksp(libs.hilt.android.compiler)
    implementation(libs.hilt.navigation.compose)
    // ViewModel Compose
    implementation(libs.androidx.lifecycle.viewmodel.compose)
}
