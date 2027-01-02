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
val betaVersion = "1.13.0-beta1"

android {
    namespace = "io.github.joynix28.dialer"
    compileSdk { version = release(37) { minorApiLevel = 2 } }

    defaultConfig {
        // Must match appPackageId in :userservice, which refuses any other caller.
        applicationId = "io.github.joynix28.phone"
        minSdk = 28
        targetSdk = 36
        // 1.9.0 is 10900: written here, not given by the CI, so that anybody building this version gets the same.
        versionCode = 11402
        versionName = "1.14.2"
        // An older one out of the same code, for the test of the updates.
        (findProperty("trialVersion") as String?)?.let { versionName = it; versionCode = 10000 }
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
        // Installs beside the other one: what is new comes here first. The same code, another name, see src/beta.
        create("beta") {
            initWith(getByName("release"))
            applicationIdSuffix = ".beta"
            matchingFallbacks += "release"
        }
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
                "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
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
    onVariants(selector().withBuildType("beta")) { v -> 
        // Each beta counts higher than the one before, or the app would not take it for an update: 1.7.0-beta2 is 1070002.
        val (a, b, c, n) = Regex("""(\d+)\.(\d+)\.(\d+)-beta(\d+)""").matchEntire(betaVersion)!!.destructured
        val code = (a.toInt() * 10000 + b.toInt() * 100 + c.toInt()) * 100 + n.toInt()
        v.outputs.forEach { it.versionName.set(betaVersion); it.versionCode.set(code) }
    }
}

dependencies {
    implementation(project(":voicelab"))
    implementation(project(":hearing"))
    implementation(project(":mark"))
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
