plugins {
    id("com.android.application")
}

android {
    namespace = "com.zutnik.mic2bluetoothaec"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.zutnik.mic2bluetoothaec"
        minSdk = 31
        targetSdk = 34
        versionCode = 1
        versionName = "1.0-aec"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
}
