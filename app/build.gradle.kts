import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
}

val versions = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val keystore = Properties().apply {
    val f = rootProject.file("../local/keys/keystore.properties")
        .takeIf { it.exists() } ?: File(System.getProperty("user.home"), ".alochat/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "alochat.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "fun.techaloxd.alochat"
        minSdk = 28
        targetSdk = 36
        versionCode = versions.getProperty("client.code").toInt()
        versionName = versions.getProperty("client.name")
        // 64-bit ARM phones only: every extra ABI adds WebRTC native code (~8-20 MB)
        ndk { abiFilters += listOf("arm64-v8a") }
        packaging { jniLibs { useLegacyPackaging = true } } // compressed native libs: smaller update download
    }
    signingConfigs {
        create("release") {
            if (keystore.isNotEmpty()) {
                storeFile = file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // without ~/.alochat/keystore.properties (forks, CI) the release build is signed with the debug key
            signingConfig = signingConfigs.getByName(if (keystore.isNotEmpty()) "release" else "debug")
        }
    }
    lint {
        disable += "ChromeOsAbiSupport" // phones only (see abiFilters)
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        optIn.addAll(
            "androidx.compose.material3.ExperimentalMaterial3Api",
            "androidx.compose.material3.ExperimentalMaterial3ExpressiveApi",
            "kotlinx.serialization.ExperimentalSerializationApi",
        )
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.profileinstaller)
    implementation(libs.webrtc) // voice/video calls
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
