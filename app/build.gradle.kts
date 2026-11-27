plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Firma Release: solo desde variables de entorno (GitHub Secrets). Nada en el repositorio.
val keystorePath: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "dev.stickercreator"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.stickercreator"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "0.3.0"
    }
    signingConfigs {
        if (keystorePath != null) create("release") {
            storeFile = file(keystorePath)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":engine"))
    implementation(project(":whatsapp"))
    testImplementation("junit:junit:4.13.2")
}
