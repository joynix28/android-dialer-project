plugins {
    alias(libs.plugins.android.application)
}

// Not part of the app: it plays the part of WhatsApp on the emulator, see tools/device/deep.py.
android {
    namespace = "io.github.joynix28.trialcall"
    compileSdk = 37
    defaultConfig {
        // Under the name of another app, to see that a name alone opens nothing.
        applicationId = providers.gradleProperty("trialId").getOrElse("io.github.joynix28.trialcall")
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    kotlin { jvmToolchain(21) }
}
