plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.gta7.mobile"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.gta7.mobile"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
}
