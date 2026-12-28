import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Optional, never committed: storeFile, storePassword, keyAlias, keyPassword.
// Without it, release builds are signed with this machine's debug key.
val keystore = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

// The CI publishes it as soon as it is new, like versionName below.
val betaVersion = "1.5.0-beta1"

android {
    namespace = "io.github.joynix28.dialer"
    compileSdk = 37

    defaultConfig {
        // Must match appPackageId in :userservice, which refuses any other caller.
        applicationId = "io.github.joynix28.phone"
        minSdk = 29
        targetSdk = 36
        // The CI passes its run number so that each APK installs over the previous one.
        versionCode = providers.gradleProperty("buildNumber").map { it.toInt() }.getOrElse(1)
        versionName = "1.4.0"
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

    buildTypes {
        release {
            // Off on purpose: the recorder and its ADB link load classes by name.
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("own") ?: signingConfigs.getByName("debug")
        }
        // Installs beside the other one, with what is still being tried: see src/beta.
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            matchingFallbacks += "release"
        }
    }

    // What the beta adds, or nothing at all in the others.
    sourceSets {
        getByName("release").kotlin.directories += "src/stable/kotlin"
        getByName("debug").kotlin.directories += "src/stable/kotlin"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // Every language stays in the APK: it can be changed inside the app.
    bundle { language { enableSplit = false } }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
        compilerOptions {
            freeCompilerArgs.addAll(
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
                "-opt-in=androidx.compose.foundation.ExperimentalFoundationApi",
                "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            )
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST", "/META-INF/DEPENDENCIES", "/META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }

    lint {
        // Lint has its own CI step; a new warning must not stop an APK from being built.
        checkReleaseBuilds = false
        abortOnError = false
        textReport = true
    }
}

androidComponents {
    onVariants(selector().withBuildType("beta")) { v -> v.outputs.forEach { it.versionName.set(betaVersion) } }
}

dependencies {
    "betaImplementation"(project(":voicelab"))
    implementation(project(":aidl"))
    implementation(project(":userservice"))

    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)

    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.libadb.android)
    implementation(libs.conscrypt.android)
    implementation(libs.bcpkix)
    implementation(libs.bcprov)

    testImplementation(libs.junit)
}
