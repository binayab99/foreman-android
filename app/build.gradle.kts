import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
// The key updates must be signed with. Kept out of Git in signing/.
val key = Properties().apply { rootProject.file("signing/foreman.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) } }

android {
    namespace = "lan.home.foreman"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "lan.home.foreman"
        minSdk = 26
        // From 37 on, Android asks for a permission before an app may reach the local network, where most Silo servers are.
        targetSdk = 36
        versionCode = 11
        versionName = "3.1.0"
    }
    signingConfigs {
        if (!key.isEmpty) create("release") {
            storeFile = rootProject.file("signing/" + key.getProperty("storeFile")); storePassword = key.getProperty("password")
            keyAlias = "foreman"; keyPassword = key.getProperty("password")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.findByName("release")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin {
    compilerOptions { freeCompilerArgs.addAll("-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi", "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api", "-opt-in=androidx.compose.material3.ExperimentalMaterial3ExpressiveApi") }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.20.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213") // Android's own is only a stub in unit tests.
}
