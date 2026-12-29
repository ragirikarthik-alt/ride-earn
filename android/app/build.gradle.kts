import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// The owner's release key lives outside the source, in ../signing (never committed).
val signingDir = rootDir.resolve("../signing")
val key = Properties().apply { signingDir.resolve("keystore.properties").takeIf { it.exists() }?.inputStream()?.use(::load) }

android {
    namespace = "com.rideearn.re"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.rideearn.re"
        minSdk = 33
        targetSdk = 36
        versionCode = 7
        versionName = "1.6"
        ndk { abiFilters += "arm64-v8a" }
    }

    signingConfigs {
        if (key.isNotEmpty()) create("release") {
            storeFile = signingDir.resolve(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }

    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            // -Ptrial: a separate copy for testing on the phone without touching the real data.
            if (project.hasProperty("trial")) applicationIdSuffix = ".trial"
            // Without the key the release build is left unsigned; it never falls back to the debug key.
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.graphics.shapes)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.datastore)
    implementation(libs.serialization.json)
    implementation(libs.coroutines.android)
    implementation(libs.glance.appwidget)
    implementation(libs.lucide)
    testImplementation(libs.junit)
}
