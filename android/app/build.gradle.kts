import java.io.FileInputStream
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.isFile) {
        FileInputStream(propsFile).use { load(it) }
    }
}

val releaseStoreFilePath = keystoreProps.getProperty("storeFile")?.trim()?.takeIf { it.isNotEmpty() }
    ?: System.getenv("SIGNING_STORE_FILE")?.trim()?.takeIf { it.isNotEmpty() }
val releaseStorePassword = keystoreProps.getProperty("storePassword")?.takeIf { it.isNotEmpty() }
    ?: System.getenv("SIGNING_STORE_PASSWORD")?.takeIf { it.isNotEmpty() }
val releaseKeyAlias = keystoreProps.getProperty("keyAlias")?.trim()?.takeIf { it.isNotEmpty() }
    ?: System.getenv("SIGNING_KEY_ALIAS")?.trim()?.takeIf { it.isNotEmpty() }
val releaseKeyPassword = keystoreProps.getProperty("keyPassword")?.takeIf { it.isNotEmpty() }
    ?: System.getenv("SIGNING_KEY_PASSWORD")?.takeIf { it.isNotEmpty() }

val resolvedReleaseStoreFile = releaseStoreFilePath?.let { path ->
    rootProject.file(path).takeIf { it.isFile } ?: file(path).takeIf { it.isFile }
}
val hasCompleteReleaseSigning = resolvedReleaseStoreFile != null &&
    releaseStorePassword != null &&
    releaseKeyAlias != null &&
    releaseKeyPassword != null

android {
    namespace = "tw.edu.hhvs.classroombroadcast.sender"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "tw.edu.hhvs.classroombroadcast.sender"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (hasCompleteReleaseSigning) {
            create("release") {
                storeFile = resolvedReleaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.exifinterface)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
