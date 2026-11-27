plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val bridge = file("libs/wabridge.aar")
// Firma Release: solo desde variables de entorno (GitHub Secrets). Nada en el repositorio.
val keystorePath: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "dev.stickercreator"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.stickercreator"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "0.4.0"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }
    // El puente Go lo genera CI; sin él se compila la variante sin envío.
    sourceSets.getByName("main").java.srcDir(
        if (bridge.exists()) "src/linked/kotlin" else "src/unlinked/kotlin",
    )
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }
    // Solo teléfonos ARM: el puente nativo no se compila para x86.
    lint { disable += "ChromeOsAbiSupport" }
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
    if (bridge.exists()) implementation(files(bridge))
    testImplementation("junit:junit:4.13.2")
}
