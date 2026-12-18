plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.almaateeq.hasiba"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.almaateeq.hasiba"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.2"
    }
    // مفتاح الرفع إلى Google Play: يُقرأ من أسرار GitHub وقت بناء AAB فقط، ولا يُحفظ في المستودع.
    signingConfigs {
        if (System.getenv("UPLOAD_STORE") != null) {
            create("upload") {
                storeFile = file(System.getenv("UPLOAD_STORE"))
                storePassword = System.getenv("UPLOAD_PASSWORD")
                keyAlias = System.getenv("UPLOAD_ALIAS")
                keyPassword = System.getenv("UPLOAD_PASSWORD")
            }
        }
    }
    buildTypes {
        release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName(if (System.getenv("UPLOAD_STORE") != null) "upload" else "debug") }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // تحديثات Google Play من داخل التطبيق (مرن وإجباري)
    implementation("com.google.android.play:app-update:2.1.0")
}
