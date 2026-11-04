import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.slotted.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.slotted.app"
        minSdk = 26
        targetSdk = 35
        // CI passes -PbuildNumber=<run number>; every build gets a higher versionCode so it installs as an update.
        val buildNumber = (project.findProperty("buildNumber") as String?)?.toIntOrNull() ?: 1
        versionCode = buildNumber
        versionName = "0.2.$buildNumber"
    }

    // One permanent key for every build. Android only installs an update over an existing app when both
    // are signed with the same key. CI gets it from the SIGNING_KEYSTORE_BASE64 / SIGNING_PASSWORD secrets
    // (decoded to SLOTTED_KEYSTORE); locally you can use signing/keystore.properties (git-ignored).
    val keyProps = Properties().apply {
        val ks = System.getenv("SLOTTED_KEYSTORE")
        val pw = System.getenv("SLOTTED_KEY_PASSWORD")
        if (!ks.isNullOrBlank() && !pw.isNullOrBlank() && file(ks).exists()) {
            setProperty("storeFile", ks); setProperty("storePassword", pw)
            setProperty("keyAlias", "slotted"); setProperty("keyPassword", pw)
        } else {
            rootProject.file("signing/keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
        }
    }
    signingConfigs {
        create("slotted") {
            if (keyProps.isNotEmpty()) {
                storeFile = file(keyProps.getProperty("storeFile")).let { if (it.isAbsolute) it else rootProject.file(keyProps.getProperty("storeFile")) }
                storePassword = keyProps.getProperty("storePassword")
                keyAlias = keyProps.getProperty("keyAlias")
                keyPassword = keyProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName(if (keyProps.isNotEmpty()) "slotted" else "debug")
        }
        debug {
            if (keyProps.isNotEmpty()) signingConfig = signingConfigs.getByName("slotted")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")
}
