plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val stableKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val stableKeystoreFile = stableKeystorePath?.takeIf { it.isNotBlank() }?.let { file(it) }
val stableSigningAvailable =
    stableKeystoreFile?.isFile == true &&
    !System.getenv("ANDROID_KEYSTORE_PASSWORD").isNullOrBlank() &&
    !System.getenv("ANDROID_KEY_ALIAS").isNullOrBlank() &&
    !System.getenv("ANDROID_KEY_PASSWORD").isNullOrBlank()

android {
    namespace = "com.stardeveloperai.app"
    compileSdk = 35

    buildFeatures { buildConfig = true }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    defaultConfig {
                buildConfigField("String", "BACKEND_BASE_URL", "\"" + (System.getenv("STAR_BACKEND_URL") ?: "http://127.0.0.1:8000") + "\"")
        applicationId = "com.stardeveloperai.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 10
        versionName = "1.10"
    }

    if (stableSigningAvailable) {
        signingConfigs {
            create("stable") {
                storeFile = stableKeystoreFile
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        getByName("debug") {
            // Use the persistent key when configured; otherwise keep Android's default debug key.
            if (stableSigningAvailable) {
                signingConfig = signingConfigs.getByName("stable")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // Pure-Java Git engine; no Termux or native shell dependency.
    implementation("org.eclipse.jgit:org.eclipse.jgit:6.10.0.202406032230-r")
    // Pure-Java Git engine; no Termux or native shell dependency.
    implementation("org.eclipse.jgit:org.eclipse.jgit:6.10.0.202406032230-r")
    testImplementation("junit:junit:4.13.2")
}
