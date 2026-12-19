plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "alochat.core"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 28
        consumerProguardFiles("consumer-rules.pro")
    }
    buildFeatures { compose = true }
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
    api(platform(libs.compose.bom))
    api(libs.compose.material3)
    api(libs.compose.icons)
    api(libs.compose.ui)
    api(libs.compose.ui.tooling.preview)
    api(libs.activity.compose)
    api(libs.navigation.compose)
    api(libs.lifecycle.viewmodel.compose)
    api(libs.lifecycle.runtime.compose)
    api(libs.lifecycle.process)
    api(libs.core.ktx)
    api(libs.datastore.preferences)
    api(libs.media3.exoplayer)
    api(libs.media3.ui)
    api(libs.media3.transformer)
    api(libs.media3.effect)
    api(libs.media3.session)
    api(libs.media3.hls)
    api(libs.okhttp)
    api(libs.coil.compose)
    api(libs.coil.network)
    api(libs.coil.gif)
    api(libs.coil.video)
    api(libs.serialization.json)
    api(libs.coroutines.android)
    implementation(libs.bouncycastle)
}
