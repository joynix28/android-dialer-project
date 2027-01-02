import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val keystore = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "io.github.joynix28.shield"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        // Begins like the phone app: :userservice listens to nobody else.
        applicationId = "io.github.joynix28.phone.shield"
        minSdk = 31
        targetSdk = 36
        versionCode = 10
        versionName = "0.10"
    }

    signingConfigs {
        if (keystore.containsKey("storeFile")) {
            create("own") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    buildTypes { debug { signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug") }; release { isMinifyEnabled = false; signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug") } }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin { jvmToolchain(21); compilerOptions { freeCompilerArgs.addAll("-opt-in=androidx.compose.material3.ExperimentalMaterial3Api", "-opt-in=kotlinx.coroutines.FlowPreview", "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi") } }
    packaging { resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}") }
    lint { checkReleaseBuilds = false; abortOnError = false }
}

dependencies {
    implementation(project(":mark"))
    implementation(project(":aidl"))
    implementation(project(":userservice"))
    implementation(project(":voicelab"))
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
}
